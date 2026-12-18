package dev.chunkover.lanthanum.core.ui.event;

/** Logical origin of a pointer stream, independent of platform-specific device APIs. */
public enum PointerSource {
    MOUSE,
    TOUCH,
    PEN,
    CONTROLLER,
    TRACKED_DEVICE,
    SYNTHETIC,
    OTHER
}
