package dev.chunkover.lanthanum.core.ui.layout;

/** Insets applied between a container's bounds and its content area. */
public record Insets(double top, double right, double bottom, double left) {
    public static final Insets ZERO = new Insets(0, 0, 0, 0);

    public Insets {
        if (!finiteNonNegative(top) || !finiteNonNegative(right)
            || !finiteNonNegative(bottom) || !finiteNonNegative(left)) {
            throw new IllegalArgumentException("Insets must be finite and non-negative");
        }
    }

    private static boolean finiteNonNegative(double value) {
        return Double.isFinite(value) && value >= 0.0;
    }
}
