package dev.chunkover.lanthanum.core.scene;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.math.Ray3;
import dev.chunkover.lanthanum.core.math.Vec3;

import java.util.Objects;
import java.util.Optional;

/** Front-facing rectangular surface on local Z = 0. */
public record FlatSurfaceGeometry(Bounds2 bounds) implements SurfaceGeometry {
    public FlatSurfaceGeometry {
        Objects.requireNonNull(bounds, "bounds");
    }

    @Override
    public Optional<SurfaceIntersection> intersect(Ray3 localRay) {
        if (localRay.direction().z() >= -1.0e-12) return Optional.empty();
        double distance = -localRay.origin().z() / localRay.direction().z();
        if (distance < 0.0) return Optional.empty();

        Vec3 point = localRay.pointAt(distance);
        if (!bounds.contains(point.x(), point.y())) return Optional.empty();

        double u = (point.x() - bounds.minX()) / bounds.width();
        double v = (point.y() - bounds.minY()) / bounds.height();
        return Optional.of(new SurfaceIntersection(point, u, v));
    }
}
