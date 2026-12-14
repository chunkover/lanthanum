package dev.chunkover.lanthanum.core.scene;

import dev.chunkover.lanthanum.core.math.Vec3;

/** Result of intersecting a world-space ray with a spatial surface. */
public record RayHit(
    SpatialNode node,
    double distance,
    Vec3 worldPoint,
    Vec3 localPoint,
    double u,
    double v
) {
    public RayHit {
        if (node == null || worldPoint == null || localPoint == null) {
            throw new IllegalArgumentException("Hit values must not be null");
        }
        if (!Double.isFinite(distance) || distance < 0.0) {
            throw new IllegalArgumentException("Hit distance must be finite and non-negative");
        }
        if (!Double.isFinite(u) || !Double.isFinite(v)
            || u < 0.0 || u > 1.0 || v < 0.0 || v > 1.0) {
            throw new IllegalArgumentException("Surface coordinates must be within [0, 1]");
        }
    }
}
