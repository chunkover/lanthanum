package dev.chunkover.lanthanum.core.ui.render;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CustomGeometryCommandTest {
    @Test
    void capturesImmutableTriangleMesh() {
        List<UiMeshVertex> vertices = new ArrayList<>(List.of(
            new UiMeshVertex(0, 0), new UiMeshVertex(20, 0), new UiMeshVertex(10, 15)
        ));
        List<Integer> indices = new ArrayList<>(List.of(0, 1, 2));
        CustomGeometryCommand command = new CustomGeometryCommand(
            1, new Bounds2(0, 0, 20, 15), vertices, indices, ColorRgba.WHITE
        );

        vertices.clear();
        indices.clear();

        assertEquals(3, command.vertices().size());
        assertEquals(List.of(0, 1, 2), command.triangleIndices());
        assertThrows(UnsupportedOperationException.class, () -> command.vertices().clear());
        assertThrows(UnsupportedOperationException.class, () -> command.triangleIndices().clear());
    }

    @Test
    void rejectsInvalidMeshData() {
        Bounds2 bounds = new Bounds2(0, 0, 10, 10);
        List<UiMeshVertex> vertices = List.of(
            new UiMeshVertex(0, 0), new UiMeshVertex(10, 0), new UiMeshVertex(0, 10)
        );
        assertThrows(IllegalArgumentException.class, () -> new CustomGeometryCommand(
            1, bounds, vertices, List.of(0, 1), ColorRgba.WHITE
        ));
        assertThrows(IllegalArgumentException.class, () -> new CustomGeometryCommand(
            1, bounds, vertices, List.of(0, 1, 3), ColorRgba.WHITE
        ));
        assertThrows(IllegalArgumentException.class, () -> new CustomGeometryCommand(
            1, bounds, List.of(new UiMeshVertex(0, 0), new UiMeshVertex(1, 1)),
            List.of(0, 1, 0), ColorRgba.WHITE
        ));
    }

    @Test
    void rejectsNonFiniteVertexCoordinates() {
        assertThrows(IllegalArgumentException.class,
            () -> new UiMeshVertex(Double.NaN, 0));
    }
}
