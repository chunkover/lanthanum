package dev.chunkover.lanthanum.core.ui;

import dev.chunkover.lanthanum.core.ui.event.PointerButton;
import dev.chunkover.lanthanum.core.ui.event.PointerEventData;
import dev.chunkover.lanthanum.core.ui.event.UiEvent;
import dev.chunkover.lanthanum.core.ui.event.UiEventDispatcher;
import dev.chunkover.lanthanum.core.ui.event.UiEventType;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Routes logical pointer samples to a retained UI tree.
 *
 * This is a core-level 2D router. A platform adapter must first convert its
 * input (for example, a world-space camera ray) into root-local UI coordinates.
 * Pointer capture routes move/up events to an explicitly captured element while
 * hover and click eligibility continue to follow actual hit testing.
 */
public final class UiPointerRouter implements AutoCloseable {
    private final UiHitTester hitTester;
    private final UiEventDispatcher dispatcher;
    private final double dragThreshold;
    private final Map<Integer, PointerState> pointers = new HashMap<>();
    private boolean closed;

    public UiPointerRouter() {
        this(new UiHitTester(), new UiEventDispatcher(), 4.0);
    }

    public UiPointerRouter(UiHitTester hitTester, UiEventDispatcher dispatcher) {
        this(hitTester, dispatcher, 4.0);
    }

    public UiPointerRouter(
        UiHitTester hitTester,
        UiEventDispatcher dispatcher,
        double dragThreshold
    ) {
        this.hitTester = Objects.requireNonNull(hitTester, "hitTester");
        this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
        if (!Double.isFinite(dragThreshold) || dragThreshold < 0.0) {
            throw new IllegalArgumentException("Drag threshold must be finite and non-negative");
        }
        this.dragThreshold = dragThreshold;
    }

    public Optional<UiElement> move(UiElement root, PointerEventData data) {
        ensureOpen();
        PointerState state = stateFor(root, data.pointerId());
        state.lastData = data;
        Optional<UiElement> target = hitTester.hitTest(root, data.x(), data.y());
        updateHover(state, target.orElse(null), data);
        UiElement deliveryTarget = validCapture(state) ? state.capturedTarget : target.orElse(null);
        if (deliveryTarget != null) dispatch(deliveryTarget, UiEventType.POINTER_MOVE, data);
        updateDrag(state, data, true);
        return target;
    }

    public Optional<UiElement> press(UiElement root, PointerEventData data) {
        ensureOpen();
        requireButton(data);
        PointerState state = stateFor(root, data.pointerId());
        state.lastData = data;
        Optional<UiElement> target = hitTester.hitTest(root, data.x(), data.y());
        updateHover(state, target.orElse(null), data);
        if (state.pressedTarget != null && !state.pressedTarget.isDisposed()) {
            dispatch(state.pressedTarget, UiEventType.POINTER_CANCEL, data);
        }
        if (state.capturedTarget != null && state.capturedTarget != state.pressedTarget
            && !state.capturedTarget.isDisposed()) {
            dispatch(state.capturedTarget, UiEventType.POINTER_CANCEL, data);
        }
        state.capturedTarget = null;
        state.pressedTarget = target.orElse(null);
        state.pressedButton = data.button();
        state.pressX = data.x();
        state.pressY = data.y();
        state.dragging = false;
        target.ifPresent(element -> dispatch(element, UiEventType.POINTER_DOWN, data));
        return target;
    }

    public Optional<UiElement> release(UiElement root, PointerEventData data) {
        ensureOpen();
        requireButton(data);
        PointerState state = stateFor(root, data.pointerId());
        state.lastData = data;
        Optional<UiElement> target = hitTester.hitTest(root, data.x(), data.y());
        updateHover(state, target.orElse(null), data);
        updateDrag(state, data, false);

        UiElement deliveryTarget = validCapture(state) ? state.capturedTarget : target.orElse(null);
        if (deliveryTarget != null) dispatch(deliveryTarget, UiEventType.POINTER_UP, data);
        if (state.dragging && state.pressedTarget != null && !state.pressedTarget.isDisposed()) {
            UiElement dragTarget = validCapture(state) ? state.capturedTarget : state.pressedTarget;
            dispatch(dragTarget, UiEventType.DRAG_END, data);
        }
        if (!state.dragging && state.pressedTarget != null
            && state.pressedTarget == target.orElse(null)
            && state.pressedButton == data.button()
            && !state.pressedTarget.isDisposed()) {
            dispatch(state.pressedTarget, UiEventType.CLICK, data);
        }
        state.pressedTarget = null;
        state.pressedButton = PointerButton.NONE;
        state.capturedTarget = null;
        state.dragging = false;
        return target;
    }

    public Optional<UiElement> scroll(UiElement root, PointerEventData data) {
        ensureOpen();
        if (data.scrollX() == 0.0 && data.scrollY() == 0.0) return Optional.empty();
        PointerState state = stateFor(root, data.pointerId());
        state.lastData = data;
        Optional<UiElement> target = hitTester.hitTest(root, data.x(), data.y());
        updateHover(state, target.orElse(null), data);
        target.ifPresent(element -> dispatch(element, UiEventType.SCROLL, data));
        return target;
    }

    /** Captures subsequent move/up events to an element in this pointer's active root. */
    public boolean capturePointer(int pointerId, UiElement target) {
        ensureOpen();
        Objects.requireNonNull(target, "target");
        PointerState state = pointers.get(pointerId);
        if (state == null || state.pressedTarget == null
            || !isDescendantOrSelf(state.root, target)
            || !target.isEffectivelyVisibleAndEnabled()) return false;
        state.capturedTarget = target;
        return true;
    }

    public boolean releasePointerCapture(int pointerId) {
        ensureOpen();
        PointerState state = pointers.get(pointerId);
        if (state == null || state.capturedTarget == null) return false;
        state.capturedTarget = null;
        return true;
    }

    /** Cancels pressed/hover state for one pointer, even if its root was disposed. */
    public boolean cancel(int pointerId) {
        ensureOpen();
        PointerState state = pointers.remove(pointerId);
        if (state == null) return false;
        if (state.pressedTarget != null && !state.pressedTarget.isDisposed()) {
            dispatch(state.pressedTarget, UiEventType.POINTER_CANCEL, state.lastData);
        }
        if (state.capturedTarget != null && state.capturedTarget != state.pressedTarget
            && !state.capturedTarget.isDisposed()) {
            dispatch(state.capturedTarget, UiEventType.POINTER_CANCEL, state.lastData);
        }
        if (state.hovered != null && !state.hovered.isDisposed()) {
            dispatch(state.hovered, UiEventType.POINTER_EXIT, state.lastData);
        }
        return true;
    }

    public void cancelAll() {
        ensureOpen();
        for (Integer pointerId : pointers.keySet().toArray(Integer[]::new)) {
            cancel(pointerId);
        }
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        for (PointerState state : pointers.values()) {
            if (state.pressedTarget != null && !state.pressedTarget.isDisposed()) {
                dispatch(state.pressedTarget, UiEventType.POINTER_CANCEL, state.lastData);
            }
            if (state.capturedTarget != null && state.capturedTarget != state.pressedTarget
                && !state.capturedTarget.isDisposed()) {
                dispatch(state.capturedTarget, UiEventType.POINTER_CANCEL, state.lastData);
            }
            if (state.hovered != null && !state.hovered.isDisposed()) {
                dispatch(state.hovered, UiEventType.POINTER_EXIT, state.lastData);
            }
        }
        pointers.clear();
    }

    private PointerState stateFor(UiElement root, int pointerId) {
        Objects.requireNonNull(root, "root");
        PointerState state = pointers.get(pointerId);
        if (state != null && state.root != root) {
            cancel(pointerId);
            state = null;
        }
        if (state == null) {
            state = new PointerState(root);
            pointers.put(pointerId, state);
        }
        return state;
    }

    private void updateDrag(PointerState state, PointerEventData data, boolean emitMove) {
        if (state.pressedTarget == null || state.pressedTarget.isDisposed()
            || !state.pressedTarget.isEffectivelyVisibleAndEnabled()) return;
        double dx = data.x() - state.pressX;
        double dy = data.y() - state.pressY;
        if (!state.dragging && dx * dx + dy * dy >= dragThreshold * dragThreshold) {
            state.dragging = true;
            UiElement dragTarget = validCapture(state) ? state.capturedTarget : state.pressedTarget;
            dispatch(dragTarget, UiEventType.DRAG_START, data);
        }
        if (state.dragging && emitMove) {
            UiElement dragTarget = validCapture(state) ? state.capturedTarget : state.pressedTarget;
            dispatch(dragTarget, UiEventType.DRAG_MOVE, data);
        }
    }

    private static boolean isDescendantOrSelf(UiElement root, UiElement target) {
        UiElement current = target;
        while (current != null) {
            if (current == root) return true;
            current = current.parent();
        }
        return false;
    }

    private static boolean validCapture(PointerState state) {
        if (state.capturedTarget == null) return false;
        if (state.capturedTarget.isDisposed()
            || !state.capturedTarget.isEffectivelyVisibleAndEnabled()
            || !isDescendantOrSelf(state.root, state.capturedTarget)) {
            state.capturedTarget = null;
            return false;
        }
        return true;
    }

    private void updateHover(
        PointerState state,
        UiElement next,
        PointerEventData data
    ) {
        if (state.hovered == next) return;
        if (state.hovered != null && !state.hovered.isDisposed()) {
            dispatch(state.hovered, UiEventType.POINTER_EXIT, data);
        }
        state.hovered = next;
        if (next != null) dispatch(next, UiEventType.POINTER_ENTER, data);
    }

    private void dispatch(UiElement target, UiEventType type, PointerEventData data) {
        dispatcher.dispatch(target, new UiEvent(type, data));
    }

    private static void requireButton(PointerEventData data) {
        if (data.button() == PointerButton.NONE) {
            throw new IllegalArgumentException("A button event requires a non-NONE button");
        }
    }

    private void ensureOpen() {
        if (closed) throw new IllegalStateException("UiPointerRouter has been closed");
    }

    private static final class PointerState {
        private final UiElement root;
        private UiElement hovered;
        private UiElement pressedTarget;
        private UiElement capturedTarget;
        private double pressX;
        private double pressY;
        private boolean dragging;
        private PointerButton pressedButton = PointerButton.NONE;
        private PointerEventData lastData = PointerEventData.position(0, 0, 0);

        private PointerState(UiElement root) {
            this.root = root;
        }
    }
}
