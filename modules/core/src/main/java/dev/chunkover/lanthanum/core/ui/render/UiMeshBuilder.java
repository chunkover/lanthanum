package dev.chunkover.lanthanum.core.ui.render;

import dev.chunkover.lanthanum.core.geometry.Bounds2;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Mutable construction helper for immutable custom triangle mesh commands.
 * The builder is intended for component construction, not shared frame state.
 */
public final class UiMeshBuilder {
    private final long elementId;
    private final Bounds2 bounds;
    private final ColorRgba fallbackColor;
    private final List<UiMeshVertex> vertices = new ArrayList<>();
    private final List<Integer> triangleIndices = new ArrayList<>();

    public UiMeshBuilder(long elementId, Bounds2 bounds, ColorRgba fallbackColor) {
        if (elementId <= 0) throw new IllegalArgumentException("Element ID must be positive");
        this.elementId = elementId;
        this.bounds = Objects.requireNonNull(bounds, "bounds");
        this.fallbackColor = Objects.requireNonNull(fallbackColor, "fallbackColor");
    }

    public int addVertex(UiMeshVertex vertex) {
        vertices.add(Objects.requireNonNull(vertex, "vertex"));
        return vertices.size() - 1;
    }

    public UiMeshBuilder addTriangle(int a, int b, int c) {
        triangleIndices.add(a);
        triangleIndices.add(b);
        triangleIndices.add(c);
        return this;
    }

    public CustomGeometryCommand build() {
        return new CustomGeometryCommand(
            elementId, bounds, List.copyOf(vertices), List.copyOf(triangleIndices), fallbackColor
        );
    }
}
