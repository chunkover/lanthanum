package dev.chunkover.lanthanum.core.ui.layout;

/** Positive logical UI size. */
public record Size2(double width, double height) {
    public Size2 {
        if (!Double.isFinite(width) || !Double.isFinite(height)
            || width <= 0.0 || height <= 0.0) {
            throw new IllegalArgumentException("UI size must be finite and positive");
        }
    }
}
