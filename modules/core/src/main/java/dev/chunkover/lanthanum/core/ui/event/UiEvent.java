package dev.chunkover.lanthanum.core.ui.event;

import dev.chunkover.lanthanum.core.ui.UiElement;

/**
 * Mutable dispatch envelope. Payload is platform-neutral data owned by the
 * caller; handlers should not retain frame-scoped pointer payloads.
 */
public final class UiEvent {
    private final UiEventType type;
    private final Object payload;
    private UiElement target;
    private UiElement currentTarget;
    private UiEventPhase phase = UiEventPhase.NONE;
    private boolean propagationStopped;
    private boolean immediatePropagationStopped;
    private boolean defaultPrevented;
    private boolean dispatching;

    public UiEvent(UiEventType type) {
        this(type, null);
    }

    public UiEvent(UiEventType type, Object payload) {
        if (type == null) {
            throw new IllegalArgumentException("Event type must not be null");
        }
        this.type = type;
        this.payload = payload;
    }

    public UiEventType type() { return type; }
    public Object payload() { return payload; }
    public UiElement target() { return target; }
    public UiElement currentTarget() { return currentTarget; }
    public UiEventPhase phase() { return phase; }
    public boolean isPropagationStopped() { return propagationStopped; }
    public boolean isImmediatePropagationStopped() { return immediatePropagationStopped; }
    public boolean isDefaultPrevented() { return defaultPrevented; }
    public boolean isDispatching() { return dispatching; }

    public void stopPropagation() {
        requireDispatching();
        propagationStopped = true;
    }

    public void stopImmediatePropagation() {
        requireDispatching();
        immediatePropagationStopped = true;
        propagationStopped = true;
    }

    public void preventDefault() {
        requireDispatching();
        defaultPrevented = true;
    }

    /** Resets per-dispatch state so the same event object cannot be reused accidentally. */
    void beginDispatch(UiElement eventTarget) {
        if (dispatching || target != null) {
            throw new IllegalStateException("A UiEvent can only be dispatched once");
        }
        target = eventTarget;
        dispatching = true;
    }

    void setCurrentTarget(UiElement currentTarget, UiEventPhase phase) {
        this.currentTarget = currentTarget;
        this.phase = phase;
        immediatePropagationStopped = false;
    }

    void endDispatch() {
        currentTarget = null;
        phase = UiEventPhase.NONE;
        dispatching = false;
    }

    private void requireDispatching() {
        if (!dispatching) {
            throw new IllegalStateException("Event controls are only available during dispatch");
        }
    }
}
