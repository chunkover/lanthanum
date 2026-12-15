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
}
