package dev.chunkover.lanthanum.core.ui.event;

/** Semantic event categories understood by the platform-independent UI layer. */
public enum UiEventType {
    POINTER_ENTER,
    POINTER_EXIT,
    POINTER_MOVE,
    POINTER_DOWN,
    POINTER_UP,
    POINTER_CANCEL,
    CLICK,
    SCROLL,
    DRAG_START,
    DRAG_MOVE,
    DRAG_END,
    KEY_DOWN,
    KEY_UP,
    KEY_CANCEL,
    TEXT_INPUT,
    FOCUS_GAINED,
    FOCUS_LOST,
    CUSTOM
}
