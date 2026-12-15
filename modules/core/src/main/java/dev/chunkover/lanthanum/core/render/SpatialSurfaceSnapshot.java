package dev.chunkover.lanthanum.core.render;

import dev.chunkover.lanthanum.core.math.Transform3;

import java.util.List;
import java.util.Optional;

/**
 * Immutable render-facing description of one visible spatial surface.
 *
 * <p>Vertices remain in node-local space; the captured world transform is
 * applied by the platform renderer. Triangle indices use counter-clockwise
 * winding when viewed from the surface's positive local Z side.</p>
 */
public record SpatialSurfaceSnapshot(
    long nodeId,
    Transform3 worldTransform,
    boolean interactive,
    List<SurfaceVertex> vertices,
    List<Integer> triangleIndices,
    Optional<SpatialUiSnapshot> ui
) {
    public SpatialSurfaceSnapshot {
        if (worldTransform == null) throw new IllegalArgumentException("worldTransform must not be null");
        vertices = List.copyOf(vertices);
        triangleIndices = List.copyOf(triangleIndices);
        ui = ui == null ? Optional.empty() : ui;
        if (vertices.isEmpty() || triangleIndices.isEmpty() || triangleIndices.size() % 3 != 0) {
            throw new IllegalArgumentException("A surface snapshot must contain indexed triangles");
        }
        for (int index : triangleIndices) {
            if (index < 0 || index >= vertices.size()) {
                throw new IllegalArgumentException("Triangle index is outside the vertex list");
            }
        }
    }

    public SpatialSurfaceSnapshot(
        long nodeId,
        Transform3 worldTransform,
        boolean interactive,
        List<SurfaceVertex> vertices,
        List<Integer> triangleIndices
    ) {
        this(nodeId, worldTransform, interactive, vertices, triangleIndices, Optional.empty());
    }

    /**
     * Maps normalized surface UV coordinates to the captured triangle mesh.
     * Interpolation uses the same piecewise-linear geometry submitted by renderers.
     */
    public Optional<dev.chunkover.lanthanum.core.math.Vec3> pointAt(double u, double v) {
        if (!Double.isFinite(u) || !Double.isFinite(v)
            || u < 0.0 || u > 1.0 || v < 0.0 || v > 1.0) {
            return Optional.empty();
        }
        for (int i = 0; i < triangleIndices.size(); i += 3) {
            SurfaceVertex a = vertices.get(triangleIndices.get(i));
            SurfaceVertex b = vertices.get(triangleIndices.get(i + 1));
            SurfaceVertex c = vertices.get(triangleIndices.get(i + 2));
            double denominator = (b.v() - c.v()) * (a.u() - c.u())
                + (c.u() - b.u()) * (a.v() - c.v());
            if (Math.abs(denominator) < 1.0e-12) continue;
            double wa = ((b.v() - c.v()) * (u - c.u())
                + (c.u() - b.u()) * (v - c.v())) / denominator;
            double wb = ((c.v() - a.v()) * (u - c.u())
                + (a.u() - c.u()) * (v - c.v())) / denominator;
            double wc = 1.0 - wa - wb;
            if (wa >= -1.0e-8 && wb >= -1.0e-8 && wc >= -1.0e-8) {
                return Optional.of(a.position().multiply(wa)
                    .add(b.position().multiply(wb))
                    .add(c.position().multiply(wc)));
            }
        }
        return Optional.empty();
    }
}