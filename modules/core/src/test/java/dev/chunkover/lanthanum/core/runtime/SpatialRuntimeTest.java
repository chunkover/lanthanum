package dev.chunkover.lanthanum.core.runtime;

import dev.chunkover.lanthanum.core.math.Quaternion;
import dev.chunkover.lanthanum.core.math.Transform3;
import dev.chunkover.lanthanum.core.math.Vec3;
import dev.chunkover.lanthanum.core.placement.EntityAnchoredPlacement;
import dev.chunkover.lanthanum.core.placement.PlacementContext;
import dev.chunkover.lanthanum.core.placement.WorldPlacement;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class SpatialRuntimeTest {
    @Test
    void updatesWorldPlacementAndExposesAvailableInstance() {
        SpatialRuntime runtime = new SpatialRuntime();
        Transform3 transform = new Transform3(
            new Vec3(4, 5, 6), Quaternion.IDENTITY, Vec3.ONE
        );
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(transform));

        assertEquals(1, runtime.update(PlacementContext.empty()));
        assertTrue(instance.isAvailable());
        assertEquals(transform, instance.scene().root().localTransform());
        runtime.close();
    }

    @Test
    void entityInstanceBecomesUnavailableAndRecoversWhenAnchorReturns() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new EntityAnchoredPlacement(
            "test:anchor",
            new Transform3(new Vec3(0, 1, 0), Quaternion.IDENTITY, Vec3.ONE)
        ));

        assertEquals(0, runtime.update(PlacementContext.empty()));
        assertFalse(instance.isAvailable());

        Transform3 entity = new Transform3(
            new Vec3(8, 0, 0), Quaternion.IDENTITY, Vec3.ONE
        );
        PlacementContext available = new PlacementContext(
            Optional.empty(), Map.of("test:anchor", entity)
        );
        assertEquals(1, runtime.update(available));
        assertTrue(instance.isAvailable());
        assertEquals(new Vec3(8, 1, 0), instance.scene().root().localTransform().translation());

        assertEquals(0, runtime.update(PlacementContext.empty()));
        assertFalse(instance.isAvailable());
        runtime.close();
    }

    @Test
    void removingInstanceDisposesItsScene() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(
            new WorldPlacement(Transform3.IDENTITY)
        );
        assertTrue(runtime.removeInstance(instance));
        assertTrue(instance.isDisposed());
        assertFalse(runtime.removeInstance(instance));
        assertThrows(IllegalStateException.class, instance::scene);
        runtime.close();
    }

    @Test
    void closeDisposesEveryOwnedInstance() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance first = runtime.createInstance(
            new WorldPlacement(Transform3.IDENTITY)
        );
        SpatialInstance second = runtime.createInstance(
            new WorldPlacement(Transform3.IDENTITY)
        );

        runtime.close();

        assertTrue(first.isDisposed());
        assertTrue(second.isDisposed());
        assertTrue(runtime.isClosed());
        assertThrows(IllegalStateException.class, runtime::instances);
        assertThrows(IllegalStateException.class,
            () -> runtime.createInstance(new WorldPlacement(Transform3.IDENTITY)));
    }
}
