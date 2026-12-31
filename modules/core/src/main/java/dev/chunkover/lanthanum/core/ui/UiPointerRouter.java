package dev.chunkover.lanthanum.core.ui;

import dev.chunkover.lanthanum.core.ui.event.PointerButton;
import dev.chunkover.lanthanum.core.ui.event.PointerEventData;
import dev.chunkover.lanthanum.core.ui.event.UiEvent;
import dev.chunkover.lanthanum.core.ui.event.UiEventDispatcher;
import dev.chunkover.lanthanum.core.ui.event.UiEventType;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Routes logical pointer samples to a retained UI tree.
 *
 * <p>Each pointer tracks every held button independently. Pointer capture is
 * pointer-wide, while press, click, and drag lifecycles are button-specific.</p>
 */
public final class UiPointerRouter implements AutoCloseable {
    private final UiHitTester hitTester;
    private final UiEventDispatcher dispatcher;
    private final double dragThreshold;
    private final Consumer<UiElement> pressFocusHandler;
    private final Map<Integer, PointerState> pointers = new HashMap<>();
    private boolean closed;

    public UiPointerRouter() {
        this(new UiHitTester(), new UiEventDispatcher(), 4.0, ignored -> {});
    }

    public UiPointerRouter(UiHitTester hitTester, UiEventDispatcher dispatcher) {
        this(hitTester, dispatcher, 4.0, ignored -> {});
    }

    public UiPointerRouter(
        UiHitTester hitTester,
        UiEventDispatcher dispatcher,
        double dragThreshold
    ) {
        this(hitTester, dispatcher, dragThreshold, ignored -> {});
    }

    public UiPointerRouter(
        UiHitTester hitTester,
        UiEventDispatcher dispatcher,
        double dragThreshold,
        Consumer<UiElement> pressFocusHandler
    ) {
        this.hitTester = Objects.requireNonNull(hitTester, "hitTester");
        this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
        this.pressFocusHandler = Objects.requireNonNull(pressFocusHandler, "pressFocusHandler");
        if (!Double.isFinite(dragThreshold) || dragThreshold < 0.0) {
            throw new IllegalArgumentException("Drag threshold must be finite and non-negative");
        }
        this.dragThreshold = dragThreshold;
    }

    public Optional<UiElement> move(UiElement root, PointerEventData data) {
        ensureOpen();
        PointerState state = stateFor(root, data.pointerId());
        state.lastData = data;
        cancelInvalidState(state, data);
        if (pointers.get(data.pointerId()) != state || root.isDisposed()) return Optional.empty();
        PressState inFlight = state.presses.get(data.button());
        // A nested release for a button already in its UP callback is a no-op:
        // it must not even publish hover transitions from the nested sample.
        if (inFlight != null && inFlight.releasing) return Optional.empty();
        Optional<UiElement> target = hitTester.hitTest(root, data.x(), data.y());
        if (!updateHover(state, target.orElse(null), data) || root.isDisposed()) return Optional.empty();
        target = target.filter(element -> isValidTarget(root, element));
        UiElement deliveryTarget = validCapture(state) ? state.capturedTarget : target.orElse(null);
        if (deliveryTarget != null) dispatch(deliveryTarget, UiEventType.POINTER_MOVE, data);
        if (pointers.get(data.pointerId()) != state || root.isDisposed()) return Optional.empty();
        // POINTER_MOVE listeners may mutate the tree while a button is held.
        // Reconcile invalid presses before deriving any drag notifications.
        cancelInvalidState(state, data);
        if (pointers.get(data.pointerId()) != state || root.isDisposed()) return Optional.empty();
        updateDrags(state, data, true);
        pruneIfIdle(state);
        return pointers.get(data.pointerId()) == state
            ? target.filter(element -> isValidTarget(root, element)) : Optional.empty();
    }

    public Optional<UiElement> press(UiElement root, PointerEventData data) {
        ensureOpen();
        requireButton(data);
        PointerState state = stateFor(root, data.pointerId());
        state.lastData = data;
        cancelInvalidState(state, data);
        if (pointers.get(data.pointerId()) != state || root.isDisposed()) return Optional.empty();
        Optional<UiElement> target = hitTester.hitTest(root, data.x(), data.y());
        if (!updateHover(state, target.orElse(null), data) || root.isDisposed()) return Optional.empty();
        target = target.filter(element -> isValidTarget(root, element));

        PressState previous = state.presses.remove(data.button());
        if (previous != null) {
            try {
                cancelPress(previous, data);
            } catch (RuntimeException | Error exception) {
                // A failed cancellation still retires the old press. If it
                // was the last press, retire a distinct capture as well and
                // preserve the original failure if that notification fails.
                if (pointers.get(data.pointerId()) == state && state.presses.isEmpty()) {
                    UiElement capture = state.capturedTarget;
                    state.capturedTarget = null;
                    Throwable failure = exception;
                    if (capture != null && capture != previous.target && !capture.isDisposed()) {
                        try {
                            dispatch(capture, UiEventType.POINTER_CANCEL, data);
                        } catch (RuntimeException | Error captureFailure) {
                            failure = appendFailure(failure, captureFailure);
                        }
                    }
                    pruneIfIdle(state);
                    rethrowFailure(failure);
                }
                throw exception;
            }
            // Cancellation listeners may cancel the pointer or replace its
            // state recursively. Do not continue the superseded outer press.
            if (pointers.get(data.pointerId()) != state
                || state.presses.containsKey(data.button())) return Optional.empty();
            if (state.presses.isEmpty() && state.capturedTarget != null) {
                UiElement previousCapture = state.capturedTarget;
                state.capturedTarget = null;
                pruneIfIdle(state);
                if (previousCapture != previous.target && !previousCapture.isDisposed()) {
                    dispatch(previousCapture, UiEventType.POINTER_CANCEL, data);
                    if (pointers.get(data.pointerId()) != state) return Optional.empty();
                }
            }
        }

        PressState current = new PressState(target.orElse(null), data.x(), data.y());
        state.presses.put(data.button(), current);
        UiElement pressedTarget = current.target;
        if (pressedTarget != null && pressedTarget.isFocusable()) {
            // Focus is established before POINTER_DOWN so the element's event
            // handlers may deliberately transfer focus afterward. If the
            // handler fails, retire only this press and preserve any
            // reentrant replacement created by the handler.
            try {
                pressFocusHandler.accept(pressedTarget);
            } catch (RuntimeException | Error exception) {
                if (pointers.get(data.pointerId()) == state
                    && state.presses.get(data.button()) == current) {
                    state.presses.remove(data.button());
                    if (state.presses.isEmpty()) state.capturedTarget = null;
                }
                // A throwing focus callback may still have mutated the tree.
                // Reconcile every other held press and the live capture before
                // propagating its failure, without touching a reentrant state.
                if (pointers.get(data.pointerId()) == state) {
                    try {
                        cancelInvalidState(state, data);
                    } catch (RuntimeException | Error cancellationFailure) {
                        appendFailure(exception, cancellationFailure);
                    }
                    pruneIfIdle(state);
                }
                throw exception;
            }
        }
        // Focus callbacks are user code: they may synchronously mutate the UI
        // tree or reenter pointer routing. Do not dispatch down to a stale press.
        try {
            cancelInvalidState(state, data);
        } catch (RuntimeException | Error exception) {
            // Invalidation notifications may fail after reentrant listeners
            // have established other presses. Retire only this unannounced
            // outer press; preserve every replacement and its pointer capture.
            if (pointers.get(data.pointerId()) == state
                && state.presses.get(data.button()) == current) {
                state.presses.remove(data.button());
                if (state.presses.isEmpty()) state.capturedTarget = null;
            }
            pruneIfIdle(state);
            throw exception;
        }
        if (pointers.get(data.pointerId()) == state
            && state.presses.get(data.button()) == current
            && (pressedTarget == null || isValidTarget(root, pressedTarget))) {
            if (pressedTarget != null) {
                try {
                    dispatch(pressedTarget, UiEventType.POINTER_DOWN, data);
                } catch (RuntimeException | Error exception) {
                    // A failed DOWN callback cannot leave a press that appears
                    // fully established. Retire only this exact press; a
                    // reentrant replacement for the same button remains live.
                    if (pointers.get(data.pointerId()) == state
                        && state.presses.get(data.button()) == current) {
                        state.presses.remove(data.button());
                        if (state.presses.isEmpty()) state.capturedTarget = null;
                        pruneIfIdle(state);
                    }
                    throw exception;
                }
            }
        }

        // POINTER_DOWN listeners may synchronously detach, hide, disable, or
        // dispose the pressed target, or replace this pointer's press.
        // Reconcile only the still-current session before returning a target.
        if (pointers.get(data.pointerId()) != state || root.isDisposed()
            || state.presses.get(data.button()) != current) {
            return Optional.empty();
        }
        cancelInvalidState(state, data);
        if (pointers.get(data.pointerId()) != state || root.isDisposed()
            || state.presses.get(data.button()) != current
            || (pressedTarget != null && !isValidTarget(root, pressedTarget))) {
            return Optional.empty();
        }
        return target.filter(element -> isValidTarget(root, element));
    }

    public Optional<UiElement> release(UiElement root, PointerEventData data) {
        ensureOpen();
        requireButton(data);
        PointerState state = stateFor(root, data.pointerId());
        state.lastData = data;
        cancelInvalidState(state, data);
        if (pointers.get(data.pointerId()) != state || root.isDisposed()) return Optional.empty();
        PressState inFlight = state.presses.get(data.button());
        // A nested release for a button already in its UP callback is a no-op:
        // it must not publish hover transitions or duplicate terminal events.
        if (inFlight != null && inFlight.releasing) return Optional.empty();
        Optional<UiElement> target = hitTester.hitTest(root, data.x(), data.y());
        if (!updateHover(state, target.orElse(null), data) || root.isDisposed()) return Optional.empty();
        target = target.filter(element -> isValidTarget(root, element));

        PressState press = state.presses.get(data.button());
        if (press != null) {
            if (!updateDrag(state, press, data, false, data.button())) {
                return Optional.empty();
            }
            // DRAG_START is user code. It may detach/disable the pressed
            // element or dispose the root without replacing the PressState.
            // Reconcile that mutation before sending POINTER_UP.
            cancelInvalidState(state, data);
            if (pointers.get(data.pointerId()) != state || root.isDisposed()
                || state.presses.get(data.button()) != press) {
                return Optional.empty();
            }
        }

        boolean hasActivePress = press != null;
        boolean hasCapture = validCapture(state);
        UiElement deliveryTarget = hasCapture ? state.capturedTarget : target.orElse(null);
        if (press != null) press.releasing = true;
        if ((hasActivePress || hasCapture) && deliveryTarget != null) {
            try {
                dispatch(deliveryTarget, UiEventType.POINTER_UP, data);
            } catch (RuntimeException | Error exception) {
                // A failed UP callback aborts the release lifecycle, but it
                // must not leave the old press registered for a duplicate UP.
                // Preserve any replacement press or pointer state created by
                // the callback before it failed.
                if (press != null && pointers.get(data.pointerId()) == state
                    && state.presses.get(data.button()) == press) {
                    state.presses.remove(data.button());
                    if (state.presses.isEmpty()) state.capturedTarget = null;
                    pruneIfIdle(state);
                }
                throw exception;
            }
        }

        if (press != null) {
            // POINTER_UP listeners are user code and may cancel this pointer,
            // replace the press, detach the target, or disable it. A completed
            // cancellation must never be followed by DRAG_END or CLICK.
            if (pointers.get(data.pointerId()) != state) {
                return Optional.empty();
            }
            if (state.presses.get(data.button()) != press) {
                return target.filter(element -> isValidTarget(root, element));
            }
            cancelInvalidState(state, data);
            if (pointers.get(data.pointerId()) != state
                || state.presses.get(data.button()) != press) {
                return target.filter(element -> isValidTarget(root, element));
            }
            UiElement dragTarget = validCapture(state) ? state.capturedTarget : press.target;
            boolean emitDragEnd = press.dragging && press.target != null
                && isValidTarget(root, press.target);
            boolean emitClick = !press.dragging && press.target != null
                && press.target == target.orElse(null)
                && isValidTarget(root, press.target);

            // Retire this press before terminal callbacks. A DRAG_END or CLICK
            // listener may synchronously start another press for the same
            // button; post-callback cleanup must never remove that new press.
            state.presses.remove(data.button());
            if (state.presses.isEmpty()) state.capturedTarget = null;
            // A terminal callback may reenter routing. Retire a fully idle
            // pointer first so that reentrant input creates a fresh session.
            pruneIfIdle(state);

            if (emitDragEnd && dragTarget != null) {
                dispatch(dragTarget, UiEventType.DRAG_END, withButton(data, data.button()));
            } else if (emitClick) {
                dispatch(press.target, UiEventType.CLICK, data);
            }
            return target;
        }
        if (state.presses.isEmpty()) state.capturedTarget = null;
        pruneIfIdle(state);
        return target;
    }

    public Optional<UiElement> scroll(UiElement root, PointerEventData data) {
        ensureOpen();
        if (data.scrollX() == 0.0 && data.scrollY() == 0.0) return Optional.empty();
        PointerState state = stateFor(root, data.pointerId());
        state.lastData = data;
        cancelInvalidState(state, data);
        if (pointers.get(data.pointerId()) != state || root.isDisposed()) return Optional.empty();
        Optional<UiElement> target = hitTester.hitTest(root, data.x(), data.y());
        if (!updateHover(state, target.orElse(null), data) || root.isDisposed()) return Optional.empty();
        if (pointers.get(data.pointerId()) != state) return Optional.empty();
        target = target.filter(element -> isValidTarget(root, element));
        target.ifPresent(element -> dispatch(element, UiEventType.SCROLL, data));
        // SCROLL listeners may synchronously invalidate the hit target or
        // replace/cancel this pointer. Do not return a stale routed target.
        if (pointers.get(data.pointerId()) != state) return Optional.empty();
        Optional<UiElement> result = target.filter(element -> isValidTarget(root, element));
        pruneIfIdle(state);
        return result;
    }

    /** Captures subsequent move/up events to an element in this pointer's active root. */
    public boolean capturePointer(int pointerId, UiElement target) {
        ensureOpen();
        Objects.requireNonNull(target, "target");
        PointerState state = pointers.get(pointerId);
        if (state != null) {
            cancelInvalidState(state, state.lastData);
            if (pointers.get(pointerId) != state) return false;
        }
        if (state == null
            || state.presses.values().stream().noneMatch(
                press -> press.target != null && isValidTarget(state.root, press.target))
            || state.presses.values().stream().anyMatch(
                press -> press.target != null && !isValidTarget(state.root, press.target))
            || !isValidTarget(state.root, target)) return false;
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

    /** Cancels all held buttons and hover state for one pointer. */
    public boolean cancel(int pointerId) {
        ensureOpen();
        PointerState state = pointers.remove(pointerId);
        if (state == null) return false;
        cancelState(state);
        return true;
    }

    public void cancelAll() {
        ensureOpen();
        PointerState[] states = pointers.values().toArray(PointerState[]::new);
        // HashMap iteration order is unspecified; stable pointer ordering makes
        // cancellation notifications deterministic across runs.
        java.util.Arrays.sort(states, java.util.Comparator.comparingInt(state -> state.pointerId));
        // Remove the snapshot before callbacks. Reentrant input may establish
        // a new state, which belongs to the next cancellation request.
        for (PointerState state : states) {
            if (pointers.get(state.pointerId) == state) pointers.remove(state.pointerId);
        }

        Throwable failure = null;
        for (PointerState state : states) {
            try {
                cancelState(state);
            } catch (RuntimeException | Error exception) {
                failure = appendFailure(failure, exception);
            }
        }
        rethrowFailure(failure);
    }

    private void cancelState(PointerState state) {
        java.util.List<Map.Entry<PointerButton, PressState>> presses = new java.util.ArrayList<>();
        state.presses.forEach((button, press) -> presses.add(Map.entry(button, press)));
        UiElement capture = state.capturedTarget;
        UiElement hovered = state.hovered;
        state.presses.clear();
        state.capturedTarget = null;
        state.hovered = null;
        state.hoverGeneration++;

        boolean captureCancelledByPress = presses.stream()
            .anyMatch(entry -> entry.getValue().target == capture);
        // Retire the old hover before cancellation callbacks can reenter
        // routing and publish a new POINTER_ENTER for the same pointer.
        Throwable failure = null;
        if (hovered != null && !hovered.isDisposed()) {
            try {
                dispatch(hovered, UiEventType.POINTER_EXIT, state.lastData);
            } catch (RuntimeException | Error exception) {
                failure = appendFailure(failure, exception);
            }
        }
        for (Map.Entry<PointerButton, PressState> entry : presses) {
            UiElement target = entry.getValue().target;
            if (target == null || target.isDisposed()) continue;
            try {
                dispatch(target, UiEventType.POINTER_CANCEL,
                    withButton(state.lastData, entry.getKey()));
            } catch (RuntimeException | Error exception) {
                failure = appendFailure(failure, exception);
            }
        }
        if (capture != null && !captureCancelledByPress && !capture.isDisposed()) {
            try {
                dispatch(capture, UiEventType.POINTER_CANCEL, state.lastData);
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

        // Detach every state before invoking user callbacks. A callback may
        // call close() again or inspect the router, but it must never observe
        // a half-closed pointer session.
        PointerState[] states = pointers.values().toArray(PointerState[]::new);
        // Match cancelAll(): deterministic notification order is useful when
        // close retires several independent pointer sessions.
        java.util.Arrays.sort(states, java.util.Comparator.comparingInt(state -> state.pointerId));
        pointers.clear();

        Throwable failure = null;
        for (PointerState state : states) {
            try {
                cancelState(state);
            } catch (RuntimeException | Error exception) {
                failure = appendFailure(failure, exception);
            }
        }
        rethrowFailure(failure);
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

    private PointerState stateFor(UiElement root, int pointerId) {
        Objects.requireNonNull(root, "root");
        if (root.isDisposed()) throw new IllegalArgumentException("Pointer root has been disposed");
        PointerState state = pointers.get(pointerId);
        if (state != null && state.root != root) {
            cancel(pointerId);
            // Cancellation listeners may close the router while this outer
            // input operation is suspended. Never let it recreate state after
            // close has become terminal.
            ensureOpen();
            // The callback may also dispose the root that the outer operation
            // was about to enter. Revalidate it after returning from user code.
            if (root.isDisposed()) {
                throw new IllegalArgumentException("Pointer root has been disposed");
            }
            // Cancellation listeners may synchronously establish a newer
            // state for this pointer. Reuse it when it targets the requested
            // root instead of overwriting it with a stale outer transition.
            state = pointers.get(pointerId);
            if (state != null && state.root != root) {
                throw new IllegalStateException(
                    "Pointer state was replaced for a different root during cancellation"
                );
            }
        }
        if (state == null) {
            state = new PointerState(root, pointerId);
            pointers.put(pointerId, state);
        }
        return state;
    }

    /**
     * Ends press/capture lifecycles whose targets stopped belonging to the
     * active, enabled UI subtree. This runs before hit testing and delivery so
     * a stale press can never cause POINTER_UP to be sent to an unrelated
     * element under the pointer.
     */
    private void cancelInvalidState(PointerState state, PointerEventData data) {
        UiElement capture = state.capturedTarget;
        boolean captureCancelledByPress = false;
        java.util.List<UiElement> cancelledPressTargets = new java.util.ArrayList<>();
        java.util.List<UiElement> cancelledCaptureTargets = new java.util.ArrayList<>();
        Throwable failure = null;
        // Reconcile each button at most once per pass. Unlike a one-time
        // snapshot, this also sees invalid presses created for other buttons
        // by cancellation callbacks. The per-button guard prevents a listener
        // that continually replaces its own invalid press from looping forever.
        java.util.EnumSet<PointerButton> reconciledButtons =
            java.util.EnumSet.noneOf(PointerButton.class);
        boolean foundInvalidPress;
        do {
            foundInvalidPress = false;
            for (PointerButton button : PointerButton.values()) {
                if (reconciledButtons.contains(button)) continue;
                PressState press = state.presses.get(button);
                if (press == null || press.target == null
                    || isValidTarget(state.root, press.target)) continue;

                reconciledButtons.add(button);
                foundInvalidPress = true;
                UiElement target = press.target;
                cancelledPressTargets.add(target);
                state.presses.remove(button);
                if (target == capture) captureCancelledByPress = true;
                if (!target.isDisposed()) {
                    try {
                        dispatch(target, UiEventType.POINTER_CANCEL, withButton(data, button));
                    } catch (RuntimeException | Error exception) {
                        failure = appendFailure(failure, exception);
                    }
                }
                // A listener may synchronously cancel or replace this pointer.
                // Do not continue mutating a state that no longer belongs here.
                if (pointers.get(data.pointerId()) != state) {
                    rethrowFailure(failure);
                    return;
                }
            }
        } while (foundInvalidPress);

        // Validate the live capture, not only the snapshot from method entry.
        // Press cancellation callbacks may replace that capture and invalidate
        // the replacement before returning to this outer pass.
        UiElement liveCapture = state.capturedTarget;
        while (liveCapture != null && !isValidTarget(state.root, liveCapture)) {
            state.capturedTarget = null;
            boolean alreadyCancelled = liveCapture == capture && captureCancelledByPress;
            for (UiElement cancelledTarget : cancelledPressTargets) {
                if (cancelledTarget == liveCapture) {
                    alreadyCancelled = true;
                    break;
                }
            }
            for (UiElement cancelledTarget : cancelledCaptureTargets) {
                if (cancelledTarget == liveCapture) {
                    alreadyCancelled = true;
                    break;
                }
            }
            // Mark before dispatch so a callback that reinstalls and
            // immediately invalidates the same target cannot create an
            // unbounded cancellation loop or duplicate POINTER_CANCEL.
            cancelledCaptureTargets.add(liveCapture);
            if (!alreadyCancelled && !liveCapture.isDisposed()) {
                try {
                    dispatch(liveCapture, UiEventType.POINTER_CANCEL, data);
                } catch (RuntimeException | Error exception) {
                    failure = appendFailure(failure, exception);
                }
                if (pointers.get(data.pointerId()) != state) {
                    rethrowFailure(failure);
                    return;
                }
            }
            liveCapture = state.capturedTarget;
        }
        // Capture is pointer-wide, but it cannot outlive the final press.
        // Retire a distinct live capture with its own cancellation notification
        // instead of silently dropping it when invalidation removes every press.
        if (state.presses.isEmpty() && state.capturedTarget != null) {
            UiElement idleCapture = state.capturedTarget;
            state.capturedTarget = null;
            boolean alreadyCancelled = cancelledPressTargets.contains(idleCapture)
                || cancelledCaptureTargets.contains(idleCapture);
            if (!alreadyCancelled && !idleCapture.isDisposed()) {
                cancelledCaptureTargets.add(idleCapture);
                try {
                    dispatch(idleCapture, UiEventType.POINTER_CANCEL, data);
                } catch (RuntimeException | Error exception) {
                    failure = appendFailure(failure, exception);
                }
                if (pointers.get(data.pointerId()) != state) {
                    rethrowFailure(failure);
                    return;
                }
            }
        }
        if (failure != null) {
            // Cancellation callbacks may fail after retiring the final
            // press/capture. Do not retain an otherwise unobservable session,
            // but preserve any state established reentrantly by the callback.
            pruneIfIdle(state);
        }
        rethrowFailure(failure);
    }

    /**
     * Drops pointer sessions that no longer own any observable routing state.
     * Hovered pointers remain tracked so their next sample can emit EXIT;
     * held buttons remain tracked even when pressed outside the UI.
     */
    private void pruneIfIdle(PointerState state) {
        if (state.presses.isEmpty() && state.capturedTarget == null && state.hovered == null
            && pointers.get(state.pointerId) == state) {
            pointers.remove(state.pointerId);
        }
    }

    int trackedPointerCount() {
        return pointers.size();
    }

    private static boolean isValidTarget(UiElement root, UiElement target) {
        return !root.isDisposed() && !target.isDisposed()
            && target.isEffectivelyVisibleAndEnabled()
            && isDescendantOrSelf(root, target);
    }

    private void updateDrags(PointerState state, PointerEventData data, boolean emitMove) {
        // EnumMap entry objects may remain backed by the map. Capture immutable
        // button/press pairs so reentrant replacement cannot rewrite this sample.
        java.util.List<Map.Entry<PointerButton, PressState>> snapshot = new java.util.ArrayList<>();
        state.presses.forEach((button, press) -> snapshot.add(Map.entry(button, press)));
        for (Map.Entry<PointerButton, PressState> entry : snapshot) {
            if (pointers.get(state.pointerId) != state
                || state.presses.get(entry.getKey()) != entry.getValue()) return;
            if (!updateDrag(state, entry.getValue(), data, emitMove, entry.getKey())) return;
        }
    }

    private boolean updateDrag(
        PointerState state,
        PressState press,
        PointerEventData data,
        boolean emitMove,
        PointerButton button
    ) {
        if (pointers.get(state.pointerId) != state
            || state.presses.get(button) != press) return false;
        if (press.releasing) return true;
        if (press.target == null || press.target.isDisposed()
            || !press.target.isEffectivelyVisibleAndEnabled()) return true;
        double dx = data.x() - press.pressX;
        double dy = data.y() - press.pressY;
        PointerEventData buttonData = withButton(data, button);
        if (!press.dragging && (dx != 0.0 || dy != 0.0)
            && Math.hypot(dx, dy) >= dragThreshold) {
            press.dragging = true;
            try {
                dispatch(capturedOr(press.target, state), UiEventType.DRAG_START, buttonData);
            } catch (RuntimeException | Error exception) {
                // A failed DRAG_START cannot leave a press in a partially
                // established drag lifecycle. Retire only the original press
                // so reentrant replacement state remains untouched.
                if (pointers.get(state.pointerId) == state
                    && state.presses.get(button) == press) {
                    state.presses.remove(button);
                    if (state.presses.isEmpty()) state.capturedTarget = null;
                    pruneIfIdle(state);
                }
                throw exception;
            }
            // DRAG_START listeners may cancel the pointer, replace this
            // press, or invalidate its target/capture. Reconcile the live
            // state before considering a subsequent DRAG_MOVE.
            if (pointers.get(state.pointerId) != state) return false;
            cancelInvalidState(state, data);
            if (pointers.get(state.pointerId) != state
                || state.presses.get(button) != press
                || !isValidTarget(state.root, press.target)) return false;
        }
        if (press.dragging && emitMove) {
            dispatch(capturedOr(press.target, state), UiEventType.DRAG_MOVE, buttonData);
            if (pointers.get(state.pointerId) != state) return false;
            // DRAG_MOVE can invalidate any held button, not just the one
            // whose drag event is currently being delivered.
            cancelInvalidState(state, data);
            if (pointers.get(state.pointerId) != state
                || state.presses.get(button) != press) return false;
        }
        return true;
    }

    private static UiElement capturedOr(UiElement fallback, PointerState state) {
        return state != null && state.capturedTarget != null
            && !state.capturedTarget.isDisposed()
            && state.capturedTarget.isEffectivelyVisibleAndEnabled()
            ? state.capturedTarget
            : fallback;
    }

    private void cancelPress(PressState press, PointerEventData data) {
        if (press.target != null && !press.target.isDisposed()) {
            dispatch(press.target, UiEventType.POINTER_CANCEL, data);
        }
    }

    private static PointerEventData withButton(PointerEventData data, PointerButton button) {
        return PointerEventData.button(data.pointerId(), data.source(), data.x(), data.y(), button);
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

    private boolean updateHover(PointerState state, UiElement next, PointerEventData data) {
        if (state.hovered == next) return pointers.get(state.pointerId) == state;

        UiElement previous = state.hovered;
        state.hovered = null;
        long transition = ++state.hoverGeneration;
        if (previous != null && !previous.isDisposed()) {
            try {
                dispatch(previous, UiEventType.POINTER_EXIT, data);
            } catch (RuntimeException | Error exception) {
                // EXIT has already retired the old hover. If it was the last
                // observable state, the exceptional path must prune it too.
                pruneIfIdle(state);
                throw exception;
            }
        }

        // EXIT listeners are user code and may cancel the pointer or perform
        // a nested move. Only the transition that still owns this generation
        // may publish its ENTER; otherwise it would overwrite newer state or
        // enter an element after the pointer has already been cancelled.
        if (pointers.get(state.pointerId) != state || state.hoverGeneration != transition) {
            return false;
        }

        // EXIT listeners may have disposed, disabled, hidden, or detached
        // the target that was selected before the callback ran.
        if (next != null && !isValidTarget(state.root, next)) next = null;

        state.hovered = next;
        if (next != null) {
            long enterTransition = ++state.hoverGeneration;
            dispatch(next, UiEventType.POINTER_ENTER, data);
            if (pointers.get(state.pointerId) != state
                || state.hoverGeneration != enterTransition) {
                return false;
            }
            // ENTER listeners are user code too. If they invalidate the
            // entered element, retire that hover immediately and do not let
            // the caller deliver MOVE/DOWN/UP/SCROLL to the stale target.
            if (!isValidTarget(state.root, next)) {
                state.hovered = null;
                long exitTransition = ++state.hoverGeneration;
                if (!next.isDisposed()) {
                    try {
                        dispatch(next, UiEventType.POINTER_EXIT, data);
                    } catch (RuntimeException | Error exception) {
                        // ENTER invalidated the target and this EXIT is its
                        // terminal notification. Retire an otherwise idle
                        // pointer even when that notification fails.
                        pruneIfIdle(state);
                        throw exception;
                    }
                }
                if (pointers.get(state.pointerId) != state
                    || state.hoverGeneration != exitTransition) {
                    return false;
                }
            }
        }
        return pointers.get(state.pointerId) == state;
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
        private final int pointerId;
        private long hoverGeneration;
        private final Map<PointerButton, PressState> presses = new EnumMap<>(PointerButton.class);
        private UiElement hovered;
        private UiElement capturedTarget;
        private PointerEventData lastData = PointerEventData.position(0, 0, 0);

        private PointerState(UiElement root, int pointerId) {
            this.root = root;
            this.pointerId = pointerId;
        }
    }

    private static final class PressState {
        private final UiElement target;
        private final double pressX;
        private final double pressY;
        private boolean dragging;
        private boolean releasing;

        private PressState(UiElement target, double pressX, double pressY) {
            this.target = target;
            this.pressX = pressX;
            this.pressY = pressY;
        }
    }
}
