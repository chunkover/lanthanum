package dev.chunkover.lanthanum.core.geometry;

/** Axis-aligned rectangle in local UI coordinates. */
public record Bounds2(double minX, double minY, double maxX, double maxY) {
    public Bounds2 {
        if (!Double.isFinite(minX) || !Double.isFinite(minY)
            || !Double.isFinite(maxX) || !Double.isFinite(maxY)) {
            throw new IllegalArgumentException("Bounds must be finite");
        }
        if (maxX <= minX || maxY <= minY) {
            throw new IllegalArgumentException("Bounds must have positive width and height");
        }
    }

    public double width() {
        return maxX - minX;
    }

    public double height() {
        return maxY - minY;
    }

    public boolean contains(double x, double y) {
        return x >= minX && x <= maxX && y >= minY && y <= maxY;
    }
}
