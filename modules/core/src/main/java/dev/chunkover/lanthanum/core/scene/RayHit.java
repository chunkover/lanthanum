package dev.chunkover.lanthanum.core.scene;

import dev.chunkover.lanthanum.core.math.Vec3;

/** Result of intersecting a world-space ray with a bounded scene node. */
public record RayHit(
    SpatialNode node,
    double distance,
    Vec3 worldPoint,
    Vec3 localPoint
) {
    public RayHit {
        if (node == null || worldPoint == null || localPoint == null) {
            throw new IllegalArgumentException("Hit values must not be null");
        }
        if (!Double.isFinite(distance) || distance < 0.0) {
            throw new IllegalArgumentException("Hit distance must be finite and non-negative");
        }
    }
}
