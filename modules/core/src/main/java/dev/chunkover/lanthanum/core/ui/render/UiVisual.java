package dev.chunkover.lanthanum.core.ui.render;

import dev.chunkover.lanthanum.core.geometry.Bounds2;

import java.util.List;

/** Extension point for custom components to emit backend-neutral draw commands. */
@FunctionalInterface
public interface UiVisual {
    void emit(long elementId, Bounds2 absoluteBounds, List<UiRenderCommand> output);
}
