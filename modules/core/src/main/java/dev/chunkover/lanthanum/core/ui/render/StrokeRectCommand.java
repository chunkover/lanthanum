package dev.chunkover.lanthanum.core.ui.render;

import dev.chunkover.lanthanum.core.geometry.Bounds2;

import java.util.Objects;

public record StrokeRectCommand(
    long elementId,
    Bounds2 bounds,
    ColorRgba color,
    double thickness,
    double cornerRadius
) implements UiRenderCommand {
    public StrokeRectCommand {
        if (elementId <= 0) throw new IllegalArgumentException("Element ID must be positive");
        Objects.requireNonNull(bounds, "bounds");
        Objects.requireNonNull(color, "color");
        if (!Double.isFinite(thickness) || thickness <= 0.0
            || !Double.isFinite(cornerRadius) || cornerRadius < 0.0) {
            throw new IllegalArgumentException("Stroke dimensions are invalid");
        }
    }
}
