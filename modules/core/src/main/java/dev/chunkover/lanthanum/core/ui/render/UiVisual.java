package dev.chunkover.lanthanum.core.ui.render;

import dev.chunkover.lanthanum.core.geometry.Bounds2;

import java.util.function.Consumer;

/**
 * Extension point for custom components to emit backend-neutral draw commands.
 * Implementations should be pure during extraction and emit immutable commands.
 */
@FunctionalInterface
public interface UiVisual {
    void emit(long elementId, Bounds2 absoluteBounds, Consumer<UiRenderCommand> output);
}
