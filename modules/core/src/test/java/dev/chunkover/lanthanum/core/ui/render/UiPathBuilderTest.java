package dev.chunkover.lanthanum.core.ui.render;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class UiPathBuilderTest {
    @Test
    void tessellatesStraightAndBentPathsIntoIndexedMeshes() {
        CustomGeometryCommand line = UiPathBuilder.strokePolyline(1,
            List.of(new UiPoint(0, 5), new UiPoint(20, 5)), 2, ColorRgba.WHITE);
        assertEquals(4, line.vertices().size());
        assertEquals(List.of(0, 1, 2, 1, 3, 2), line.triangleIndices());
        assertEquals(2, line.bounds().height(), 1.0e-9);

        CustomGeometryCommand bent = UiPathBuilder.strokePolyline(2,
            List.of(new UiPoint(0, 0), new UiPoint(10, 0), new UiPoint(10, 10)),
            2, ColorRgba.WHITE);
        assertEquals(6, bent.vertices().size());
        assertEquals(12, bent.triangleIndices().size());
        assertTrue(bent.bounds().width() >= 11.0);
        assertTrue(bent.bounds().height() >= 11.0);
    }

    @Test
    void tessellatesQuadraticAndCubicBezierCurves() {
        CustomGeometryCommand quadratic = UiPathBuilder.strokeQuadraticBezier(3,
            new UiPoint(0, 0), new UiPoint(10, 20), new UiPoint(20, 0),
            8, 1.5, ColorRgba.WHITE);
        assertEquals(18, quadratic.vertices().size());
        assertEquals(48, quadratic.triangleIndices().size());

        CustomGeometryCommand cubic = UiPathBuilder.strokeCubicBezier(4,
            new UiPoint(0, 0), new UiPoint(0, 20), new UiPoint(20, 20), new UiPoint(20, 0),
            12, 1.5, ColorRgba.WHITE);
        assertEquals(26, cubic.vertices().size());
        assertEquals(72, cubic.triangleIndices().size());
        assertTrue(cubic.bounds().maxY() > 14.0);
    }

    @Test
    void rejectsInvalidPathsAndThickness() {
        assertThrows(IllegalArgumentException.class, () -> UiPathBuilder.strokePolyline(
            1, List.of(new UiPoint(0, 0)), 1, ColorRgba.WHITE));
        assertThrows(IllegalArgumentException.class, () -> UiPathBuilder.strokePolyline(
            1, List.of(new UiPoint(0, 0), new UiPoint(0, 0)), 1, ColorRgba.WHITE));
        assertThrows(IllegalArgumentException.class, () -> UiPathBuilder.strokePolyline(
            1, List.of(new UiPoint(0, 0), new UiPoint(1, 0)), 0, ColorRgba.WHITE));
    }
}
