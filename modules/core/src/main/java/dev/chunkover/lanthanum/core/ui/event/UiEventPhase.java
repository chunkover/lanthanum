package dev.chunkover.lanthanum.core.ui.event;

/** Current stage of an event's propagation through the component tree. */
public enum UiEventPhase {
    NONE,
    CAPTURE,
    TARGET,
    BUBBLE
}
