package dev.chunkover.lanthanum.core.scene;

import dev.chunkover.lanthanum.core.math.Ray3;

import java.util.Optional;

/**
 * Local-space ray-intersection contract for a spatial surface.
 *
 * Implementations own their front-face policy and must return UV coordinates
 * consistent with the visual surface parameterization.
 */
@FunctionalInterface
public interface SurfaceGeometry {
    Optional<SurfaceIntersection> intersect(Ray3 localRay);
}
