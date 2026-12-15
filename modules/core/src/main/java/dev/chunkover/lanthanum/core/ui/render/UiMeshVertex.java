package dev.chunkover.lanthanum.core.ui.render;

/** One vertex in a custom UI mesh, expressed in absolute logical UI coordinates. */
public record UiMeshVertex(double x, double y) {
    public UiMeshVertex {
        if (!Double.isFinite(x) || !Double.isFinite(y)) {
            throw new IllegalArgumentException("Vertex coordinates must be finite");
        }
    }
}
