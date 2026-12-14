package dev.chunkover.lanthanum.core.ui.layout;

/** Non-negative logical UI size. */
public record Size2(double width, double height) {
    public static final Size2 ZERO = new Size2(0, 0);

    public Size2 {
        if (!Double.isFinite(width) || !Double.isFinite(height)
            || width < 0.0 || height < 0.0) {
            throw new IllegalArgumentException("UI size must be finite and non-negative");
        }
    }
}
