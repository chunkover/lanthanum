package dev.chunkover.lanthanum.core.ui.layout;

import dev.chunkover.lanthanum.core.ui.UiElement;

/** Computes local child bounds from a container's current bounds and properties. */
@FunctionalInterface
public interface Layout {
    void arrange(UiElement container);
}
