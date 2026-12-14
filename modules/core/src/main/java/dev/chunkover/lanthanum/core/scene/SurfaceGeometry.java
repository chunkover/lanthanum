package dev.chunkover.lanthanum.core.scene;

import dev.chunkover.lanthanum.core.math.Ray3;
import dev.chunkover.lanthanum.core.math.Vec3;

import java.util.Optional;

/**
 * Local-space ray-intersection contract for a spatial surface.
 *
 * Implementations own their front-face policy and must return UV coordinates
 * consistent with the visual surface parameterization. Renderable custom
 * surfaces may also provide local points for normalized UV samples.
 */
@FunctionalInterface
public interface SurfaceGeometry {
    Optional<SurfaceIntersection> intersect(Ray3 localRay);

    /** Returns a local-space point for UV, or empty when no mesh mapping is exposed. */
    default Optional<Vec3> pointAt(double u, double v) {
        return Optional.empty();
    }
}
