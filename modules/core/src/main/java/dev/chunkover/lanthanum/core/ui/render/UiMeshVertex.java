package dev.chunkover.lanthanum.core.ui.render;

/**
 * One vertex in a custom UI mesh. Position uses absolute logical UI
 * coordinates; UV values are normalized texture coordinates. A null vertex
 * color means that the command's uniform color should be used.
 */
public record UiMeshVertex(double x, double y, double u, double v, ColorRgba color) {
    public UiMeshVertex(double x, double y) {
        this(x, y, 0.0, 0.0, null);
    }

    public UiMeshVertex(double x, double y, double u, double v) {
        this(x, y, u, v, null);
    }

    public UiMeshVertex {
        if (!Double.isFinite(x) || !Double.isFinite(y)
            || !Double.isFinite(u) || !Double.isFinite(v)) {
            throw new IllegalArgumentException("Vertex coordinates and UV values must be finite");
        }
    }
}
