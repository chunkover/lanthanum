package dev.chunkover.lanthanum.core.render;

import dev.chunkover.lanthanum.core.math.Vec3;

/** Immutable vertex in a surface's local coordinate space. */
public record SurfaceVertex(Vec3 position, double u, double v) {
    public SurfaceVertex {
        if (position == null) throw new IllegalArgumentException("position must not be null");
        if (!Double.isFinite(u) || !Double.isFinite(v)
            || u < 0.0 || u > 1.0 || v < 0.0 || v > 1.0) {
            throw new IllegalArgumentException("UV coordinates must be finite and within [0, 1]");
        }
    }
}
