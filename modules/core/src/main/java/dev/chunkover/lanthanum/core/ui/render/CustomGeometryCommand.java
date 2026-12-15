package dev.chunkover.lanthanum.core.ui.render;

import dev.chunkover.lanthanum.core.geometry.Bounds2;

import java.util.List;
import java.util.Objects;

/**
 * Backend-neutral custom triangle mesh emitted by a {@link UiVisual}.
 *
 * <p>Vertex coordinates use the same absolute logical coordinate space as
 * {@link #bounds()}. Indices are grouped in triples and define front-facing
 * triangles according to the target backend's winding convention.</p>
 */
public record CustomGeometryCommand(
    long elementId,
    Bounds2 bounds,
    List<UiMeshVertex> vertices,
    List<Integer> triangleIndices,
    ColorRgba color
) implements UiRenderCommand {
    public CustomGeometryCommand {
        if (elementId <= 0) throw new IllegalArgumentException("Element ID must be positive");
        Objects.requireNonNull(bounds, "bounds");
        vertices = List.copyOf(Objects.requireNonNull(vertices, "vertices"));
        triangleIndices = List.copyOf(Objects.requireNonNull(triangleIndices, "triangleIndices"));
        Objects.requireNonNull(color, "color");
        if (vertices.size() < 3) throw new IllegalArgumentException("A mesh needs at least three vertices");
        if (triangleIndices.isEmpty() || triangleIndices.size() % 3 != 0) {
            throw new IllegalArgumentException("Triangle indices must contain one or more triples");
        }
        for (int index : triangleIndices) {
            if (index < 0 || index >= vertices.size()) {
                throw new IllegalArgumentException("Triangle index is outside the vertex list");
            }
        }
    }
}
