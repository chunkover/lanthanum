package dev.chunkover.lanthanum.core.ui.render;

import dev.chunkover.lanthanum.core.geometry.Bounds2;

/** Backend-neutral drawing instruction emitted by a UI visual. */
public interface UiRenderCommand {
    long elementId();
    Bounds2 bounds();
}
