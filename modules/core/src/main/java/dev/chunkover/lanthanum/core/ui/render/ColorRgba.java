package dev.chunkover.lanthanum.core.ui.render;

/** Normalized RGBA color value; transfer-function conversion belongs to the renderer. */
public record ColorRgba(double red, double green, double blue, double alpha) {
    public static final ColorRgba WHITE = new ColorRgba(1, 1, 1, 1);
    public static final ColorRgba BLACK = new ColorRgba(0, 0, 0, 1);
    public static final ColorRgba TRANSPARENT = new ColorRgba(0, 0, 0, 0);

    public ColorRgba {
        if (!channel(red) || !channel(green) || !channel(blue) || !channel(alpha)) {
            throw new IllegalArgumentException("Color channels must be finite and within [0, 1]");
        }
    }

    private static boolean channel(double value) {
        return Double.isFinite(value) && value >= 0.0 && value <= 1.0;
    }
}
