package dev.chunkover.lanthanum.core.render;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.math.Quaternion;
import dev.chunkover.lanthanum.core.math.Transform3;
import dev.chunkover.lanthanum.core.math.Vec3;
import dev.chunkover.lanthanum.core.placement.PlacementContext;
import dev.chunkover.lanthanum.core.placement.WorldPlacement;
import dev.chunkover.lanthanum.core.runtime.SpatialRuntime;
import dev.chunkover.lanthanum.core.ui.layout.Size2;
import dev.chunkover.lanthanum.core.ui.widget.UiPanel;
import dev.chunkover.lanthanum.core.ui.render.ColorRgba;
import dev.chunkover.lanthanum.core.ui.render.FillRectCommand;
import dev.chunkover.lanthanum.core.scene.SurfaceGeometry;
import dev.chunkover.lanthanum.core.scene.SurfaceIntersection;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class SpatialFrameExtractorTest {
    @Test
    void extractsVisibleFlatSurfacesWithWorldTransformsAndTriangles() {
        try (SpatialRuntime runtime = new SpatialRuntime()) {
            Transform3 placement = new Transform3(
                new Vec3(4, 2, -3), Quaternion.IDENTITY, Vec3.ONE
            );
            var instance = runtime.createInstance(new WorldPlacement(placement));
            runtime.update(PlacementContext.empty());
            var panel = instance.scene().root().setSurfaceBounds(new Bounds2(0, 0, 2, 1));

            SpatialFrameSnapshot frame = new SpatialFrameExtractor(2, 1).extract(runtime);

            assertEquals(1, frame.surfaceCount());
            SpatialSurfaceSnapshot surface = frame.surfaces().getFirst();
            assertEquals(panel.id(), surface.nodeId());
            assertEquals(placement, surface.worldTransform());
            assertEquals(6, surface.vertices().size());
            assertEquals(12, surface.triangleIndices().size());
            assertEquals(new Vec3(2, 1, 0), surface.vertices().getLast().position());
            assertTrue(surface.interactive());
        }
    }

    @Test
    void composesNestedTransformsAndSkipsHiddenSubtrees() {
        try (SpatialRuntime runtime = new SpatialRuntime()) {
            var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
            runtime.update(PlacementContext.empty());
            var root = instance.scene().root();
            var parent = new dev.chunkover.lanthanum.core.scene.SpatialNode()
                .setLocalTransform(new Transform3(new Vec3(1, 0, 0), Quaternion.IDENTITY, Vec3.ONE));
            var child = new dev.chunkover.lanthanum.core.scene.SpatialNode()
                .setLocalTransform(new Transform3(new Vec3(0, 2, 0), Quaternion.IDENTITY, Vec3.ONE))
                .setSurfaceBounds(new Bounds2(0, 0, 1, 1));
            root.addChild(parent);
            parent.addChild(child);

            SpatialFrameSnapshot frame = new SpatialFrameExtractor(1, 1).extract(runtime);
            assertEquals(new Vec3(1, 2, 0), frame.surfaces().getFirst().worldTransform().translation());

            parent.setVisible(false);
            assertTrue(new SpatialFrameExtractor().extract(runtime).isEmpty());
        }
    }

    @Test
    void omitsHitOnlyGeometryAndUnavailableInstances() {
        try (SpatialRuntime runtime = new SpatialRuntime()) {
            var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
            instance.scene().root().setSurfaceGeometry(ray -> Optional.empty());
            SpatialFrameExtractor extractor = new SpatialFrameExtractor(1, 1);

            assertTrue(extractor.extract(runtime).isEmpty());
            runtime.update(PlacementContext.empty());
            assertTrue(extractor.extract(runtime).isEmpty());
        }
    }

    @Test
    void curvedSurfaceIsTessellatedIntoImmutableVertices() {
        try (SpatialRuntime runtime = new SpatialRuntime()) {
            var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
            runtime.update(PlacementContext.empty());
            SurfaceGeometry curved = new SurfaceGeometry() {
                @Override
                public Optional<SurfaceIntersection> intersect(dev.chunkover.lanthanum.core.math.Ray3 ray) {
                    return Optional.empty();
                }

                @Override
                public Optional<Vec3> pointAt(double u, double v) {
                    return Optional.of(new Vec3(u, v, (u - 0.5) * (u - 0.5)));
                }
            };
            instance.scene().root().setSurfaceGeometry(curved);

            SpatialFrameSnapshot frame = new SpatialFrameExtractor(4, 3).extract(runtime);
            assertEquals(1, frame.surfaceCount());
            assertEquals(20, frame.surfaces().getFirst().vertices().size());
            assertEquals(72, frame.surfaces().getFirst().triangleIndices().size());
            assertEquals(0.25, frame.surfaces().getFirst().vertices().get(0).position().z());
        }
    }

    @Test
    void rejectsInvalidTessellationAndDefensivelyCopiesSnapshotLists() {
        assertThrows(IllegalArgumentException.class, () -> new SpatialFrameExtractor(0, 4));
        assertThrows(IllegalArgumentException.class, () -> new SpatialFrameExtractor(4, 257));
        assertThrows(UnsupportedOperationException.class,
            () -> new SpatialFrameSnapshot(java.util.List.of()).surfaces().add(null));
    }

    @Test
    void extractsRetainedUiIntoImmutableSurfaceSnapshot() {
        try (SpatialRuntime runtime = new SpatialRuntime()) {
            var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
            runtime.update(PlacementContext.empty());
            UiPanel ui = new UiPanel(new Size2(160, 90), new ColorRgba(0.1, 0.2, 0.3, 1.0), 4);
            ui.setBounds(new Bounds2(0, 0, 160, 90));
            ui.setBorder(ColorRgba.WHITE, 1.0);
            instance.scene().root()
                .setSurfaceBounds(new Bounds2(0, 0, 1.6, 0.9))
                .setUiRoot(ui);

            SpatialSurfaceSnapshot surface = new SpatialFrameExtractor(2, 2)
                .extract(runtime).surfaces().getFirst();

            assertTrue(surface.ui().isPresent());
            assertEquals(160.0, surface.ui().orElseThrow().width());
            assertEquals(90.0, surface.ui().orElseThrow().height());
            assertEquals(2, surface.ui().orElseThrow().renderList().size());
            assertInstanceOf(FillRectCommand.class,
                surface.ui().orElseThrow().renderList().commands().getFirst());
            assertThrows(UnsupportedOperationException.class,
                () -> surface.ui().orElseThrow().renderList().commands().clear());
        }
    }


    @Test
    void snapshotMapsUvThroughCapturedCurvedTriangles() {
        try (SpatialRuntime runtime = new SpatialRuntime()) {
            var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
            runtime.update(PlacementContext.empty());
            SurfaceGeometry curved = new SurfaceGeometry() {
                @Override
                public Optional<SurfaceIntersection> intersect(dev.chunkover.lanthanum.core.math.Ray3 ray) {
                    return Optional.empty();
                }

                @Override
                public Optional<Vec3> pointAt(double u, double v) {
                    return Optional.of(new Vec3(u, v, u * v));
                }
            };
            instance.scene().root().setSurfaceGeometry(curved);
            SpatialSurfaceSnapshot surface = new SpatialFrameExtractor(8, 8)
                .extract(runtime).surfaces().getFirst();

            Vec3 mapped = surface.pointAt(0.25, 0.25).orElseThrow();
            assertEquals(0.25, mapped.x(), 1.0e-9);
            assertEquals(0.25, mapped.y(), 1.0e-9);
            assertEquals(0.0625, mapped.z(), 1.0e-9);
            assertTrue(surface.pointAt(-0.1, 0.5).isEmpty());
        }
    }
}
