package dev.chunkover.lanthanum.core.scene;

import dev.chunkover.lanthanum.core.math.Vec3;

/** Local-space surface intersection with normalized logical UV coordinates. */
public record SurfaceIntersection(Vec3 localPoint, double u, double v) {
    public SurfaceIntersection {
        if (localPoint == null) throw new IllegalArgumentException("Local point must not be null");
        if (!Double.isFinite(u) || !Double.isFinite(v)
            || u < 0.0 || u > 1.0 || v < 0.0 || v > 1.0) {
            throw new IllegalArgumentException("Surface coordinates must be finite and within [0, 1]");
        }
    }
}
