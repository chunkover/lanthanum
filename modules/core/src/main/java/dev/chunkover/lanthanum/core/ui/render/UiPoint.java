package dev.chunkover.lanthanum.core.ui.render;

/** A point in absolute logical UI coordinates. */
public record UiPoint(double x, double y) {
    public UiPoint {
        if (!Double.isFinite(x) || !Double.isFinite(y)) {
            throw new IllegalArgumentException("Point coordinates must be finite");
        }
    }
}
