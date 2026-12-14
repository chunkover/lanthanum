package dev.chunkover.lanthanum.core.placement;

import dev.chunkover.lanthanum.core.math.Quaternion;
import dev.chunkover.lanthanum.core.math.Transform3;
import dev.chunkover.lanthanum.core.math.Vec3;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class PlacementStrategyTest {
    @Test
    void worldPlacementIsIndependentOfPlatformPose() {
        Transform3 world = new Transform3(
            new Vec3(4, 5, 6), Quaternion.IDENTITY, Vec3.ONE
        );
        assertEquals(Optional.of(world),
            new WorldPlacement(world).resolve(PlacementContext.empty()));
    }

    @Test
    void cameraRelativePlacementComposesInCameraSpace() {
        Transform3 camera = new Transform3(
            new Vec3(10, 0, 0),
            Quaternion.axisAngle(new Vec3(0, 1, 0), Math.PI / 2),
            Vec3.ONE
        );
        Transform3 offset = new Transform3(
            new Vec3(0, 0, 2), Quaternion.IDENTITY, Vec3.ONE
        );

        Transform3 resolved = new CameraRelativePlacement(offset)
            .resolve(PlacementContext.camera(camera)).orElseThrow();

        assertEquals(12.0, resolved.translation().x(), 1.0e-9);
        assertEquals(0.0, resolved.translation().y(), 1.0e-9);
        assertEquals(0.0, resolved.translation().z(), 1.0e-9);
        assertEquals(camera.rotation().x(), resolved.rotation().x(), 1.0e-9);
        assertEquals(camera.rotation().y(), resolved.rotation().y(), 1.0e-9);
        assertEquals(camera.rotation().z(), resolved.rotation().z(), 1.0e-9);
        assertEquals(camera.rotation().w(), resolved.rotation().w(), 1.0e-9);
    }

    @Test
    void entityPlacementIsUnavailableUntilAnchorExists() {
        EntityAnchoredPlacement placement = new EntityAnchoredPlacement(
            "example:entity-42",
            new Transform3(new Vec3(0, 2, 0), Quaternion.IDENTITY, Vec3.ONE)
        );
        assertTrue(placement.resolve(PlacementContext.empty()).isEmpty());

        Transform3 entity = new Transform3(
            new Vec3(5, 0, 0), Quaternion.IDENTITY, Vec3.ONE
        );
        PlacementContext context = new PlacementContext(
            Optional.empty(), Map.of("example:entity-42", entity)
        );
        assertEquals(new Vec3(5, 2, 0),
            placement.resolve(context).orElseThrow().translation());
    }

    @Test
    void placementContextCopiesEntityPoseMap() {
        java.util.HashMap<String, Transform3> mutable = new java.util.HashMap<>();
        PlacementContext context = new PlacementContext(Optional.empty(), mutable);
        mutable.put("example:late", Transform3.IDENTITY);

        assertTrue(context.entityTransforms().isEmpty());
        assertThrows(UnsupportedOperationException.class,
            () -> context.entityTransforms().put("example:other", Transform3.IDENTITY));
    }
}
