package dev.chunkover.lanthanum.core.ui.render;

import dev.chunkover.lanthanum.core.geometry.Bounds2;

import java.util.Objects;

public record TextCommand(
    long elementId,
    Bounds2 bounds,
    String text,
    double fontSize,
    ColorRgba color,
    TextAlignment alignment
) implements UiRenderCommand {
    public TextCommand {
        if (elementId <= 0) throw new IllegalArgumentException("Element ID must be positive");
        Objects.requireNonNull(bounds, "bounds");
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(color, "color");
        Objects.requireNonNull(alignment, "alignment");
        if (!Double.isFinite(fontSize) || fontSize <= 0.0) {
            throw new IllegalArgumentException("Font size must be finite and positive");
        }
    }
}
