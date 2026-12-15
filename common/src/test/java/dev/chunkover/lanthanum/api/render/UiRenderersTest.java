package dev.chunkover.lanthanum.api.render;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.math.Transform3;
import dev.chunkover.lanthanum.core.math.Vec3;
import dev.chunkover.lanthanum.core.render.SpatialSurfaceSnapshot;
import dev.chunkover.lanthanum.core.render.SpatialUiSnapshot;
import dev.chunkover.lanthanum.core.render.SurfaceVertex;
import dev.chunkover.lanthanum.core.ui.render.UiRenderCommand;
import dev.chunkover.lanthanum.core.ui.render.UiRenderList;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class UiRenderersTest {
    @Test
    void dispatchesCustomCommandThroughSharedContext() {
        AtomicInteger calls = new AtomicInteger();
        UiRenderers.Registration registration = UiRenderers.register(
            TestCommand.class,
            (command, context) -> {
                assertEquals(42L, command.elementId());
                assertEquals(1L, context.surface().nodeId());
                assertEquals(320.0, context.ui().width());
                calls.incrementAndGet();
            }
        );

        try {
            assertTrue(UiRenderers.dispatch(new TestCommand(42, new Bounds2(0, 0, 10, 10)), context()));
            assertEquals(1, calls.get());
        } finally {
            registration.close();
        }
        assertFalse(UiRenderers.dispatch(new TestCommand(42, new Bounds2(0, 0, 10, 10)), context()));
    }

    @Test
    void rejectsDuplicateExactCommandRegistrationAndAllowsReregistrationAfterClose() {
        UiRenderers.Registration registration = UiRenderers.register(TestCommand.class, (command, context) -> {});
        try {
            assertThrows(IllegalStateException.class,
                () -> UiRenderers.register(TestCommand.class, (command, context) -> {}));
        } finally {
            registration.close();
        }
        assertDoesNotThrow(() -> {
            UiRenderers.Registration next = UiRenderers.register(TestCommand.class, (command, context) -> {});
            next.close();
        });
    }

    private static UiRenderContext context() {
        SpatialSurfaceSnapshot surface = new SpatialSurfaceSnapshot(
            1L,
            Transform3.IDENTITY,
            false,
            List.of(
                new SurfaceVertex(new Vec3(0, 0, 0), 0, 0),
                new SurfaceVertex(new Vec3(1, 0, 0), 1, 0),
                new SurfaceVertex(new Vec3(0, 1, 0), 0, 1)
            ),
            List.of(0, 1, 2)
        );
        return new UiRenderContext(surface,
            new SpatialUiSnapshot(320, 180, new UiRenderList(List.of())),
            Map.of());
    }

    private record TestCommand(long elementId, Bounds2 bounds) implements UiRenderCommand {
    }
}
