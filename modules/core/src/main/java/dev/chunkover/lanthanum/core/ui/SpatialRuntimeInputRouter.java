package dev.chunkover.lanthanum.core.ui;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.math.Ray3;
import dev.chunkover.lanthanum.core.runtime.SpatialInstance;
import dev.chunkover.lanthanum.core.runtime.SpatialRuntime;
import dev.chunkover.lanthanum.core.scene.RayHit;
import dev.chunkover.lanthanum.core.scene.SpatialNode;
import dev.chunkover.lanthanum.core.ui.event.PointerButton;

import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Routes one platform pointer across every available scene in a spatial runtime.
 *
 * <p>The nearest scene surface wins globally, so a nearer surface without a UI
 * root still occludes interactive surfaces behind it. Platform adapters supply
 * the current world ray and complete logical held-button set; this class owns scene/UI
 * registration and pointer routing.</p>
 *
 * <p>Call from the same client/runtime thread that mutates the runtime and UI.
 * This class does not read platform input, perform camera projection, or own
 * the runtime and its scenes.</p>
 */
public final class SpatialRuntimeInputRouter implements AutoCloseable {
    private static final int POINTER_ID = 0;

    private final SpatialRuntime runtime;
    private final Map<SpatialInstance, InstanceState> states = new IdentityHashMap<>();
    private InstanceState activeState;
    private Set<PointerButton> previousButtons = Set.of();
    private final EnumSet<PointerButton> activeButtons = EnumSet.noneOf(PointerButton.class);
    private boolean closed;

    public SpatialRuntimeInputRouter(SpatialRuntime runtime) {
        this.runtime = Objects.requireNonNull(runtime, "runtime");
    }

    /**
     * Compatibility overload for adapters that expose one logical button.
     */
    public boolean update(Optional<Ray3> ray, PointerButton button) {
        Objects.requireNonNull(button, "button");
        return update(ray, button == PointerButton.NONE ? Set.of() : Set.of(button));
    }

    /**
     * Updates pointer position and the complete set of currently held buttons.
     *
     * <p>Button transitions are diffed independently. Releases are delivered
     * before presses in enum order, preventing one button from overwriting the
     * lifecycle of another button held by the same pointer.</p>
     *
     * @param ray current world-space pointer ray, or empty when no camera/input
     *            ray is available (which cancels any active pointer sequence)
     * @param buttons complete set of held logical buttons; {@code NONE} is not
     *                a valid member
     */
    public boolean update(Optional<Ray3> ray, Set<PointerButton> buttons) {
        ensureOpen();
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

        synchronizeInstances();
        if (ray.isEmpty()) {
            cancelActive();
            previousButtons = snapshot;
            return false;
        }

        Ray3 currentRay = ray.get();
        InstanceState nextState = nearestState(currentRay);
        if (nextState != activeState) {
            cancelActive();
            activeState = nextState;
        }

        boolean overUiSurface = activeState != null
            && activeState.router.move(activeState.instance.scene(), POINTER_ID, currentRay).isPresent();

        if (activeState != null) {
            for (PointerButton previous : PointerButton.values()) {
                if (previous != PointerButton.NONE && activeButtons.contains(previous)
                    && !currentButtons.contains(previous)) {
                    activeState.router.release(
                        activeState.instance.scene(), POINTER_ID, currentRay, previous
                    );
                    activeButtons.remove(previous);
                }
            }
            for (PointerButton current : PointerButton.values()) {
                if (current != PointerButton.NONE && currentButtons.contains(current)
                    && !previousButtons.contains(current)) {
                    activeState.router.press(
                        activeState.instance.scene(), POINTER_ID, currentRay, current
                    );
                    activeButtons.add(current);
                }
            }
        }
        previousButtons = snapshot;
        return overUiSurface;
    }

    /**
     * Routes a scroll sample to the nearest registered UI surface.
     *
     * <p>The current ray is used to update hover state before the scroll event.
     * Scroll samples do not alter the held-button state.</p>
     *
     * @return true when the ray intersects a registered UI surface
     */
    public boolean scroll(Optional<Ray3> ray, double scrollX, double scrollY) {
        ensureOpen();
        Objects.requireNonNull(ray, "ray");
        if (!Double.isFinite(scrollX) || !Double.isFinite(scrollY)) {
            throw new IllegalArgumentException("Scroll deltas must be finite");
        }
        if (ray.isEmpty() || (scrollX == 0.0 && scrollY == 0.0)) return false;

        synchronizeInstances();
        InstanceState nextState = nearestState(ray.get());
        if (nextState != activeState) {
            cancelActive();
            activeState = nextState;
        }
        if (activeState == null) return false;

        activeState.router.move(activeState.instance.scene(), POINTER_ID, ray.get());
        return activeState.router.scroll(
            activeState.instance.scene(), POINTER_ID, ray.get(), scrollX, scrollY
        ).isPresent();
    }

    /** Cancels any active pointer sequence and resets the sampled button state. */
    public void cancel() {
        ensureOpen();
        cancelActive();
        previousButtons = Set.of();
    }

    @Override
    public void close() {
        if (closed) return;
        for (InstanceState state : states.values()) state.close();
        states.clear();
        activeState = null;
        activeButtons.clear();
        previousButtons = Set.of();
        closed = true;
    }

    private void synchronizeInstances() {
        List<SpatialInstance> current = runtime.instances();
        for (SpatialInstance existing : List.copyOf(states.keySet())) {
            if (!current.contains(existing) || existing.isDisposed()) {
                InstanceState removed = states.remove(existing);
                if (removed == activeState) {
                    activeState = null;
                    activeButtons.clear();
                }
                removed.close();
            }
        }
        for (SpatialInstance instance : current) {
            states.computeIfAbsent(instance, InstanceState::new).refreshRegistrations();
        }
    }

    private InstanceState nearestState(Ray3 ray) {
        InstanceState nearest = null;
        double nearestDistance = Double.POSITIVE_INFINITY;
        for (SpatialInstance instance : runtime.instances()) {
            if (!instance.isAvailable() || instance.isDisposed()) continue;
            InstanceState state = states.get(instance);
            if (state == null) continue;
            Optional<RayHit> hit = instance.scene().hitTest(ray);
            if (hit.isPresent() && hit.get().distance() < nearestDistance) {
                nearest = state;
                nearestDistance = hit.get().distance();
            }
        }
        return nearest;
    }

    private void cancelActive() {
        if (activeState != null) activeState.router.cancel(POINTER_ID);
        activeState = null;
        activeButtons.clear();
    }

    private void ensureOpen() {
        if (closed) throw new IllegalStateException("SpatialRuntimeInputRouter has been closed");
    }

    private static final class InstanceState implements AutoCloseable {
        private final SpatialInstance instance;
        private final SpatialUiRouter router = new SpatialUiRouter();
        private final Map<SpatialNode, Registration> registered = new IdentityHashMap<>();
        private boolean closed;

        private InstanceState(SpatialInstance instance) {
            this.instance = instance;
        }

        private void refreshRegistrations() {
            if (closed || instance.isDisposed()) return;
            Map<SpatialNode, Registration> discovered = new IdentityHashMap<>();
            collect(instance.scene().root(), discovered);

            for (Map.Entry<SpatialNode, Registration> entry : discovered.entrySet()) {
                Registration previous = registered.get(entry.getKey());
                Registration current = entry.getValue();
                if (!current.equals(previous)) {
                    if (previous != null) router.unregister(entry.getKey());
                    router.register(
                        entry.getKey(), current.root(), current.logicalWidth(), current.logicalHeight()
                    );
                    registered.put(entry.getKey(), current);
                }
            }

            for (SpatialNode existing : List.copyOf(registered.keySet())) {
                if (!discovered.containsKey(existing)) {
                    router.unregister(existing);
                    registered.remove(existing);
                }
            }
        }

        private static void collect(SpatialNode node, Map<SpatialNode, Registration> output) {
            if (!node.isVisible()) return;
            if (node.isInteractive() && node.surfaceGeometry().isPresent()) {
                node.uiRoot().filter(root -> !root.isDisposed()).ifPresent(root -> {
                    Bounds2 bounds = root.bounds();
                    output.put(node, new Registration(root, bounds.width(), bounds.height()));
                });
            }
            for (SpatialNode child : node.children()) collect(child, output);
        }

        private record Registration(UiElement root, double logicalWidth, double logicalHeight) {}

        @Override
        public void close() {
            if (closed) return;
            router.close();
            registered.clear();
            closed = true;
        }
    }
}
