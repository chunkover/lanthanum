package dev.chunkover.lanthanum.core.ui.render;

/** Immutable normalized texture rectangle using a top-left origin. */
public record TextureRegion(double minU, double minV, double maxU, double maxV) {
    public static final TextureRegion FULL = new TextureRegion(0, 0, 1, 1);

    public TextureRegion {
        if (!Double.isFinite(minU) || !Double.isFinite(minV)
            || !Double.isFinite(maxU) || !Double.isFinite(maxV)) {
            throw new IllegalArgumentException("Texture coordinates must be finite");
        }
        if (minU < 0 || minV < 0 || maxU > 1 || maxV > 1 || minU >= maxU || minV >= maxV) {
            throw new IllegalArgumentException("Texture region must be a non-empty rectangle within [0, 1]");
        }
    }

    public double width() { return maxU - minU; }
    public double height() { return maxV - minV; }
}
