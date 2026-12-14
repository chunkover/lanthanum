package dev.chunkover.lanthanum.core.ui.render;

import dev.chunkover.lanthanum.core.geometry.Bounds2;

import java.util.Objects;

public record FillRectCommand(
    long elementId,
    Bounds2 bounds,
    ColorRgba color,
    double cornerRadius
) implements UiRenderCommand {
    public FillRectCommand {
        if (elementId <= 0) throw new IllegalArgumentException("Element ID must be positive");
        Objects.requireNonNull(bounds, "bounds");
        Objects.requireNonNull(color, "color");
        if (!Double.isFinite(cornerRadius) || cornerRadius < 0.0) {
            throw new IllegalArgumentException("Corner radius must be finite and non-negative");
        }
    }
}
