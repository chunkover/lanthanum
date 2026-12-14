package dev.chunkover.lanthanum.core.ui.render;

import dev.chunkover.lanthanum.core.geometry.Bounds2;

import java.util.Objects;

public record ImageCommand(
    long elementId,
    Bounds2 bounds,
    String resourceId,
    ColorRgba tint
) implements UiRenderCommand {
    public ImageCommand {
        if (elementId <= 0) throw new IllegalArgumentException("Element ID must be positive");
        Objects.requireNonNull(bounds, "bounds");
        Objects.requireNonNull(resourceId, "resourceId");
        Objects.requireNonNull(tint, "tint");
        if (resourceId.isBlank()) throw new IllegalArgumentException("Resource ID must not be blank");
    }
}
