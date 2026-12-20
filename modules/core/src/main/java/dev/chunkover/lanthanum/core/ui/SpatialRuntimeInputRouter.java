package dev.chunkover.lanthanum.core.ui;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.math.Ray3;
import dev.chunkover.lanthanum.core.runtime.SpatialInstance;
import dev.chunkover.lanthanum.core.runtime.SpatialRuntime;
import dev.chunkover.lanthanum.core.scene.RayHit;
import dev.chunkover.lanthanum.core.scene.SpatialNode;
import dev.chunkover.lanthanum.core.ui.event.PointerButton;
import dev.chunkover.lanthanum.core.ui.event.PointerInputQueue;
import dev.chunkover.lanthanum.core.ui.event.PointerInputQueue.PointerInputEvent;
import dev.chunkover.lanthanum.core.ui.event.PointerSource;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Routes independent platform pointers across every available scene in a spatial runtime.
 *
 * <p>The nearest scene surface wins globally for each pointer, so a nearer
 * surface without a UI root still occludes interactive surfaces behind it.
 * Platform adapters supply world rays and complete held-button sets; this
 * class owns scene/UI registration and pointer routing.</p>
 *
 * <p>Call from the same client/runtime thread that mutates the runtime and UI.
 * This class does not read platform input, perform camera projection, or own
 * the runtime and its scenes.</p>
 */
public final class SpatialRuntimeInputRouter implements AutoCloseable {
    /** Conventional ID retained for single-pointer platform adapters. */
    public static final int DEFAULT_POINTER_ID = 0;

    private final SpatialRuntime runtime;
    private final Consumer<UiElement> pressFocusHandler;
    private final Map<SpatialInstance, InstanceState> instances = new IdentityHashMap<>();
    private final Map<Integer, RuntimePointerState> pointers = new HashMap<>();
    private final Map<Integer, Object> updateTransitions = new HashMap<>();
    private final Set<Integer> overflowQuarantinedPointers = new HashSet<>();
    private long instanceSyncGeneration;
    private boolean closed;

    public SpatialRuntimeInputRouter(SpatialRuntime runtime) {
        this(runtime, ignored -> {});
    }

    /**
     * Creates a runtime router that requests keyboard focus when a pointer
     * presses a focusable UI element. The callback runs before POINTER_DOWN,
     * allowing event handlers to intentionally override the default focus.
     */
    public SpatialRuntimeInputRouter(
        SpatialRuntime runtime, Consumer<UiElement> pressFocusHandler
    ) {
        this.runtime = Objects.requireNonNull(runtime, "runtime");
        this.pressFocusHandler = Objects.requireNonNull(pressFocusHandler, "pressFocusHandler");
    }

    /** Compatibility overload for a single pointer and one logical button. */
    public boolean update(Optional<Ray3> ray, PointerButton button) {
        return update(DEFAULT_POINTER_ID, PointerSource.MOUSE, ray, button);
    }

    /** Compatibility overload for a single pointer and one logical button. */
    public boolean update(int pointerId, Optional<Ray3> ray, PointerButton button) {
        return update(pointerId, PointerSource.MOUSE, ray, button);
    }

    public boolean update(
        int pointerId, PointerSource source, Optional<Ray3> ray, PointerButton button
    ) {
        Objects.requireNonNull(button, "button");
        return update(
            pointerId, source, ray,
            button == PointerButton.NONE ? Set.of() : Set.of(button)
        );
    }

    /** Updates the default pointer using its complete set of held logical buttons. */
    public boolean update(Optional<Ray3> ray, Set<PointerButton> buttons) {
        return update(DEFAULT_POINTER_ID, PointerSource.MOUSE, ray, buttons);
    }

    /** Updates a pointer while retaining its explicit source category. */
    public boolean update(
        int pointerId, PointerSource source, Optional<Ray3> ray, Set<PointerButton> buttons
    ) {
        return updateInternal(pointerId, source, ray, buttons);
    }

    /**
     * Updates one pointer and its complete set of currently held buttons.
     *
     * <p>Button transitions are diffed independently. Releases are delivered
     * before presses in enum order. A button already held during a scene change
     * is cancelled on the old scene and is not synthetically pressed or
     * released on the new scene.</p>
     *
     * @param pointerId non-negative logical pointer identifier
     * @param ray current world-space pointer ray, or empty when no ray is available
     * @param buttons complete set of held logical buttons; {@code NONE} is invalid
     * @return true when the nearest surface under this pointer is a registered UI surface
     */
    public boolean update(int pointerId, Optional<Ray3> ray, Set<PointerButton> buttons) {
        return updateInternal(pointerId, PointerSource.MOUSE, ray, buttons);
    }

    private boolean updateInternal(
        int pointerId, PointerSource source, Optional<Ray3> ray, Set<PointerButton> buttons
    ) {
        ensureOpen();
        Objects.requireNonNull(source, "source");
        requirePointerId(pointerId);
        Objects.requireNonNull(ray, "ray");
        Objects.requireNonNull(buttons, "buttons");

        EnumSet<PointerButton> currentButtons = EnumSet.noneOf(PointerButton.class);
        for (PointerButton button : buttons) {
            Objects.requireNonNull(button, "button");
            if (button == PointerButton.NONE) {
                throw new IllegalArgumentException("Held button set must not contain NONE");
            }
            currentButtons.add(button);
        }
        Set<PointerButton> snapshot = Set.copyOf(currentButtons);
        Object transition = new Object();
        updateTransitions.put(pointerId, transition);

        if (!synchronizeInstances()) return false;
        if (!isCurrentUpdate(pointerId, transition, null)) return false;

        RuntimePointerState pointer = pointers.computeIfAbsent(
            pointerId, ignored -> new RuntimePointerState()
        );
        if (!isCurrentUpdate(pointerId, transition, pointer)) return false;
        requireStableSource(pointer, source);
        if (overflowQuarantinedPointers.contains(pointerId)) {
            if (snapshot.isEmpty()) {
                overflowQuarantinedPointers.remove(pointerId);
                pointer.previousButtons = Set.of();
            } else {
                cancelActive(pointerId, pointer);
                if (!isCurrentUpdate(pointerId, transition, pointer)) return false;
                pointer.previousButtons = snapshot;
                return false;
            }
        }
        if (ray.isEmpty()) {
            cancelActive(pointerId, pointer);
            if (!isCurrentUpdate(pointerId, transition, pointer)) return false;
            pointer.previousButtons = snapshot;
            return false;
        }

        Ray3 currentRay = ray.get();
        InstanceState nextState = nearestState(currentRay);
        if (nextState != pointer.activeState) {
            cancelActive(pointerId, pointer);
            if (!isCurrentUpdate(pointerId, transition, pointer)) return false;
            pointer.activeState = nextState;
        }

        InstanceState active = pointer.activeState;
        boolean overUiSurface = active != null
            && active.router.move(active.instance.scene(), pointerId, currentRay, source).isPresent();
        if (!isCurrentUpdate(pointerId, transition, pointer)) return false;

        if (active != null && pointer.activeState == active) {
            for (PointerButton previous : PointerButton.values()) {
                if (previous != PointerButton.NONE && pointer.activeButtons.contains(previous)
                    && !currentButtons.contains(previous)) {
                    active.router.release(
                        active.instance.scene(), pointerId, currentRay, previous, source
                    );
                    if (!isCurrentUpdate(pointerId, transition, pointer)) return false;
                    if (pointer.activeState != active) return false;
                    pointer.activeButtons.remove(previous);
                }
            }
            for (PointerButton current : PointerButton.values()) {
                if (current != PointerButton.NONE && currentButtons.contains(current)
                    && !pointer.previousButtons.contains(current)) {
                    active.router.press(
                        active.instance.scene(), pointerId, currentRay, current, source
                    );
                    if (!isCurrentUpdate(pointerId, transition, pointer)) return false;
                    if (pointer.activeState != active) return false;
                    pointer.activeButtons.add(current);
                }
            }
        }
        if (!isCurrentUpdate(pointerId, transition, pointer)) return false;
        pointer.previousButtons = snapshot;
        return overUiSurface;
    }

    private boolean isCurrentUpdate(
        int pointerId, Object transition, RuntimePointerState expectedPointer
    ) {
        return !closed && updateTransitions.get(pointerId) == transition
            && (expectedPointer == null || pointers.get(pointerId) == expectedPointer);
    }

    /**
     * Drains and applies discrete pointer transitions in their original FIFO order.
     *
     * <p>Run this on the runtime/UI thread. A press and release queued between
     * two ticks are dispatched as two distinct transitions rather than being
     * lost in a sampled held-button snapshot. Button state is shared with the
     * regular {@link #update(Optional, Set)} path.</p>
     *
     * @return number of events drained and processed
     */
    public int processQueuedInput(PointerInputQueue queue) {
        ensureOpen();
        Objects.requireNonNull(queue, "queue");
        List<PointerInputEvent> events = queue.drain();
        for (PointerInputEvent event : events) {
            int pointerId = event.pointerId();
            if (overflowQuarantinedPointers.contains(pointerId)
                && (event.type() == PointerInputEvent.Type.MOVE
                    || event.type() == PointerInputEvent.Type.PRESS
                    || event.type() == PointerInputEvent.Type.RELEASE)) {
                // Queued transitions do not contain a complete held-button
                // snapshot. Only update(..., completeHeldButtons) may release
                // an overflow quarantine.
                continue;
            }
            switch (event.type()) {
                case MOVE -> {
                    RuntimePointerState pointer = pointers.get(pointerId);
                    Set<PointerButton> held = pointer == null ? Set.of() : pointer.previousButtons;
                    updateInternal(pointerId, event.source(), event.ray(), held);
                }
                case PRESS -> {
                    RuntimePointerState pointer = pointers.get(pointerId);
                    EnumSet<PointerButton> held = EnumSet.noneOf(PointerButton.class);
                    if (pointer != null) held.addAll(pointer.previousButtons);
                    held.add(event.button());
                    updateInternal(pointerId, event.source(), event.ray(), held);
                }
                case RELEASE -> {
                    RuntimePointerState pointer = pointers.get(pointerId);
                    EnumSet<PointerButton> held = EnumSet.noneOf(PointerButton.class);
                    if (pointer != null) held.addAll(pointer.previousButtons);
                    held.remove(event.button());
                    updateInternal(pointerId, event.source(), event.ray(), held);
                }
                case CANCEL -> {
                    RuntimePointerState cancelled = pointers.remove(pointerId);
                    if (cancelled != null) cancelActive(pointerId, cancelled);
                    // Ordinary cancellation ends the current source stream but
                    // must not clear an overflow quarantine established earlier
                    // in this same drained batch.
                }
                case OVERFLOW_CANCEL -> {
                    cancel(pointerId);
                    overflowQuarantinedPointers.add(pointerId);
                }
            }
        }
        return events.size();
    }

    /** Scrolls the default pointer. */
    public boolean scroll(Optional<Ray3> ray, double scrollX, double scrollY) {
        return scroll(DEFAULT_POINTER_ID, PointerSource.MOUSE, ray, scrollX, scrollY);
    }

    /** Routes one pointer's scroll sample to its nearest registered UI surface. */
    public boolean scroll(int pointerId, Optional<Ray3> ray, double scrollX, double scrollY) {
        return scroll(pointerId, PointerSource.MOUSE, ray, scrollX, scrollY);
    }

    public boolean scroll(
        int pointerId, PointerSource source, Optional<Ray3> ray, double scrollX, double scrollY
    ) {
        ensureOpen();
        requirePointerId(pointerId);
        Objects.requireNonNull(ray, "ray");
        Objects.requireNonNull(source, "source");
        if (!Double.isFinite(scrollX) || !Double.isFinite(scrollY)) {
            throw new IllegalArgumentException("Scroll deltas must be finite");
        }
        if (ray.isEmpty() || (scrollX == 0.0 && scrollY == 0.0)
            || overflowQuarantinedPointers.contains(pointerId)) return false;

        Object transition = new Object();
        updateTransitions.put(pointerId, transition);
        if (!synchronizeInstances()) return false;
        if (!isCurrentUpdate(pointerId, transition, null)) return false;
        RuntimePointerState pointer = pointers.computeIfAbsent(
            pointerId, ignored -> new RuntimePointerState()
        );
        if (!isCurrentUpdate(pointerId, transition, pointer)) return false;
        requireStableSource(pointer, source);
        InstanceState nextState = nearestState(ray.get());
        if (nextState != pointer.activeState) {
            cancelActive(pointerId, pointer);
            if (!isCurrentUpdate(pointerId, transition, pointer)) return false;
            pointer.activeState = nextState;
        }
        InstanceState active = pointer.activeState;
        if (active == null) return false;

        active.router.move(active.instance.scene(), pointerId, ray.get(), source);
        if (!isCurrentUpdate(pointerId, transition, pointer) || pointer.activeState != active) {
            return false;
        }
        return active.router.scroll(
            active.instance.scene(), pointerId, ray.get(), scrollX, scrollY, source
        ).isPresent() && isCurrentUpdate(pointerId, transition, pointer);
    }

    /** Cancels and forgets one pointer's active state. */
    /**
     * Captures subsequent movement and release for an active pointer to an
     * element in the pointer's currently active spatial UI root.
     */
    public boolean capturePointer(int pointerId, UiElement target) {
        ensureOpen();
        requirePointerId(pointerId);
        Objects.requireNonNull(target, "target");
        RuntimePointerState pointer = pointers.get(pointerId);
        return pointer != null && pointer.activeState != null
            && pointer.activeState.router.capturePointer(pointerId, target);
    }

    /** Releases pointer-wide capture while preserving the active button sequence. */
    public boolean releasePointerCapture(int pointerId) {
        ensureOpen();
        requirePointerId(pointerId);
        RuntimePointerState pointer = pointers.get(pointerId);
        return pointer != null && pointer.activeState != null
            && pointer.activeState.router.releasePointerCapture(pointerId);
    }

    public boolean cancel(int pointerId) {
        ensureOpen();
        requirePointerId(pointerId);
        overflowQuarantinedPointers.remove(pointerId);
        updateTransitions.remove(pointerId);
        RuntimePointerState pointer = pointers.remove(pointerId);
        if (pointer == null) return false;
        cancelActive(pointerId, pointer);
        return true;
    }

    /**
     * Cancels a pointer and suppresses new presses until a complete held-button
     * snapshot reports that every button has been released.
     *
     * <p>Use this when the platform temporarily loses input focus: native
     * release callbacks may not arrive while the window is inactive.</p>
     */
    public void quarantine(int pointerId) {
        ensureOpen();
        requirePointerId(pointerId);
        cancel(pointerId);
        overflowQuarantinedPointers.add(pointerId);
    }

    /**
     * Cancels and forgets all active pointers and clears every quarantine.
     *
     * <p>This is a full input-session reset for lifecycle boundaries where the
     * platform has already discarded the old physical input state. It must not
     * be used for transient focus loss; use {@link #quarantine(int)} instead.</p>
     */
    public void cancel() {
        ensureOpen();
        List<Map.Entry<Integer, RuntimePointerState>> states = List.copyOf(pointers.entrySet());
        pointers.clear();
        updateTransitions.clear();
        overflowQuarantinedPointers.clear();
        Throwable failure = null;
        for (Map.Entry<Integer, RuntimePointerState> entry : states) {
            RuntimePointerState pointer = entry.getValue();
            InstanceState active = pointer.activeState;
            pointer.activeState = null;
            pointer.activeButtons.clear();
            if (active == null) continue;
            try {
                active.router.cancel(entry.getKey());
            } catch (RuntimeException | Error exception) {
                failure = appendFailure(failure, exception);
            }
        }
        rethrowFailure(failure);
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        InstanceState[] states = instances.values().toArray(InstanceState[]::new);
        instances.clear();
        pointers.clear();
        updateTransitions.clear();
        overflowQuarantinedPointers.clear();
        instanceSyncGeneration++;

        Throwable failure = null;
        for (InstanceState state : states) {
            try {
                state.close();
            } catch (RuntimeException | Error exception) {
                failure = appendFailure(failure, exception);
            }
        }
        rethrowFailure(failure);
    }

    private boolean synchronizeInstances() {
        long generation = ++instanceSyncGeneration;
        List<SpatialInstance> current = runtime.instances();
        Throwable failure = null;
        for (SpatialInstance existing : List.copyOf(instances.keySet())) {
            if (!isCurrentInstanceSync(generation)) return false;
            if (!current.contains(existing) || existing.isDisposed()) {
                InstanceState removed = instances.remove(existing);
                if (removed == null) continue;
                boolean superseded = false;
                for (Map.Entry<Integer, RuntimePointerState> entry : List.copyOf(pointers.entrySet())) {
                    if (!isCurrentInstanceSync(generation)) {
                        superseded = true;
                        break;
                    }
                    RuntimePointerState pointer = entry.getValue();
                    if (pointer.activeState != removed) continue;
                    // Detach before callbacks so a nested synchronization sees
                    // this pointer as no longer owned by the retiring instance.
                    pointer.activeState = null;
                    pointer.activeButtons.clear();
                    try {
                        removed.router.cancel(entry.getKey());
                    } catch (RuntimeException | Error exception) {
                        failure = appendFailure(failure, exception);
                    }
                    if (!isCurrentInstanceSync(generation)) {
                        superseded = true;
                        break;
                    }
                }
                // The state has already been removed from the registry. Even if
                // a cancellation callback starts a newer synchronization, no
                // later pass can discover and close this retired state for us.
                // Always close it before honoring the superseding transition.
                try {
                    removed.close();
                } catch (RuntimeException | Error exception) {
                    failure = appendFailure(failure, exception);
                }
                if (superseded || !isCurrentInstanceSync(generation)) {
                    rethrowFailure(failure);
                    return false;
                }
            }
        }
        rethrowFailure(failure);
        for (SpatialInstance instance : current) {
            if (!isCurrentInstanceSync(generation)) return false;
            if (!runtime.instances().contains(instance) || instance.isDisposed()) continue;
            InstanceState state = instances.computeIfAbsent(
                instance, candidate -> new InstanceState(candidate, pressFocusHandler)
            );
            state.refreshRegistrations();
            if (!isCurrentInstanceSync(generation)) return false;
        }
        return isCurrentInstanceSync(generation);
    }

    private boolean isCurrentInstanceSync(long generation) {
        return !closed && instanceSyncGeneration == generation;
    }

    private InstanceState nearestState(Ray3 ray) {
        InstanceState nearest = null;
        double nearestDistance = Double.POSITIVE_INFINITY;
        for (SpatialInstance instance : runtime.instances()) {
            if (!instance.isAvailable() || instance.isDisposed()) continue;
            InstanceState state = instances.get(instance);
            if (state == null) continue;
            Optional<RayHit> hit = instance.scene().hitTest(ray);
            if (hit.isPresent() && hit.get().distance() < nearestDistance) {
                nearest = state;
                nearestDistance = hit.get().distance();
            }
        }
        return nearest;
    }

    private static void requireStableSource(RuntimePointerState pointer, PointerSource source) {
        if (pointer.source == null) {
            pointer.source = source;
        } else if (pointer.source != source) {
            throw new IllegalStateException(
                "Pointer source cannot change while its pointer ID is active; cancel it first"
            );
        }
    }

    private static void cancelActive(int pointerId, RuntimePointerState pointer) {
        InstanceState active = pointer.activeState;
        pointer.activeState = null;
        pointer.activeButtons.clear();
        if (active != null) active.router.cancel(pointerId);
    }

    private static void rethrowFailure(Throwable failure) {
        if (failure instanceof RuntimeException runtimeException) throw runtimeException;
        if (failure instanceof Error error) throw error;
    }

    private static Throwable appendFailure(Throwable previous, Throwable next) {
        if (previous == null) return next;
        if (previous != next) previous.addSuppressed(next);
        return previous;
    }

    private static void requirePointerId(int pointerId) {
        if (pointerId < 0) throw new IllegalArgumentException("Pointer ID must be non-negative");
    }

    private void ensureOpen() {
        if (closed) throw new IllegalStateException("SpatialRuntimeInputRouter has been closed");
    }

    private static final class RuntimePointerState {
        private InstanceState activeState;
        private PointerSource source;
        private Set<PointerButton> previousButtons = Set.of();
        private final EnumSet<PointerButton> activeButtons = EnumSet.noneOf(PointerButton.class);
    }

    private static final class InstanceState implements AutoCloseable {
        private final SpatialInstance instance;
        private final SpatialUiRouter router;

        private final Map<SpatialNode, Registration> registered = new IdentityHashMap<>();
        private long refreshGeneration;
        private boolean closed;

        private InstanceState(
            SpatialInstance instance, Consumer<UiElement> pressFocusHandler
        ) {
            this.instance = instance;
            this.router = new SpatialUiRouter(pressFocusHandler);
        }

        private void refreshRegistrations() {
            if (closed || instance.isDisposed()) return;
            long generation = ++refreshGeneration;
            Map<SpatialNode, Registration> discovered = new IdentityHashMap<>();
            collect(instance.scene().root(), discovered);

            for (Map.Entry<SpatialNode, Registration> entry : discovered.entrySet()) {
                if (!isCurrentRefresh(generation)) return;
                SpatialNode node = entry.getKey();
                Registration previous = registered.get(node);
                Registration current = entry.getValue();
                if (current.equals(previous)) continue;

                // Retire our bookkeeping before callbacks. A nested refresh can
                // then establish the new authoritative registration without
                // the outer refresh later overwriting it.
                if (previous != null) {
                    registered.remove(node, previous);
                    router.unregister(node);
                    if (!isCurrentRefresh(generation)) return;
                }

                router.register(
                    node, current.root(), current.logicalWidth(), current.logicalHeight()
                );
                if (!isCurrentRefresh(generation)) return;
                registered.put(node, current);
            }

            for (SpatialNode existing : List.copyOf(registered.keySet())) {
                if (!isCurrentRefresh(generation)) return;
                if (!discovered.containsKey(existing)) {
                    Registration previous = registered.remove(existing);
                    if (previous == null) continue;
                    router.unregister(existing);
                    if (!isCurrentRefresh(generation)) return;
                }
            }
        }

        private boolean isCurrentRefresh(long generation) {
            return !closed && !instance.isDisposed() && refreshGeneration == generation;
        }

        private static void collect(SpatialNode node, Map<SpatialNode, Registration> output) {
            if (!node.isVisible()) return;
            if (node.isInteractive() && node.surfaceGeometry().isPresent()) {
                node.uiRoot().filter(root -> !root.isDisposed()).ifPresent(root -> {
                    Bounds2 bounds = root.bounds();
                    output.put(node, new Registration(
                        root, bounds.width(), bounds.height(), ancestry(node)
                    ));
                });
            }
            for (SpatialNode child : node.children()) collect(child, output);
        }

        private static List<SpatialNode> ancestry(SpatialNode node) {
            java.util.ArrayList<SpatialNode> path = new java.util.ArrayList<>();
            SpatialNode current = node.parent().orElse(null);
            while (current != null) {
                path.add(current);
                current = current.parent().orElse(null);
            }
            return List.copyOf(path);
        }

        private record Registration(
            UiElement root,
            double logicalWidth,
            double logicalHeight,
            List<SpatialNode> ancestry
        ) {}

        @Override
        public void close() {
            if (closed) return;
            closed = true;
            refreshGeneration++;
            registered.clear();
            router.close();
        }
    }
}
