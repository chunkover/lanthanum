package dev.chunkover.lanthanum.core.scene;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.math.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FlatSurfaceGeometryTest {
    @Test
    void mapsNormalizedCoordinatesToLocalPlane() {
        FlatSurfaceGeometry surface = new FlatSurfaceGeometry(
            new Bounds2(-2, -1, 2, 3)
        );

        assertEquals(new Vec3(-2, -1, 0), surface.pointAt(0, 0).orElseThrow());
        assertEquals(new Vec3(0, 1, 0), surface.pointAt(0.5, 0.5).orElseThrow());
        assertEquals(new Vec3(2, 3, 0), surface.pointAt(1, 1).orElseThrow());
    }

    @Test
    void rejectsOutOfRangeSurfaceCoordinates() {
        FlatSurfaceGeometry surface = new FlatSurfaceGeometry(
            new Bounds2(-1, -1, 1, 1)
        );
        assertThrows(IllegalArgumentException.class, () -> surface.pointAt(1.1, 0.5));
    }
}
