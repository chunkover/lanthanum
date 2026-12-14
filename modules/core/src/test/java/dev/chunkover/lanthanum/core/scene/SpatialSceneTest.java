package dev.chunkover.lanthanum.core.scene;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.math.Quaternion;
import dev.chunkover.lanthanum.core.math.Ray3;
import dev.chunkover.lanthanum.core.math.Transform3;
import dev.chunkover.lanthanum.core.math.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SpatialSceneTest {
    @Test
    void findsFrontFacingSurfaceHit() {
        SpatialScene scene = new SpatialScene();
        SpatialNode panel = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 2), Quaternion.IDENTITY, Vec3.ONE
            ));
        scene.root().addChild(panel);

        RayHit hit = scene.hitTest(new Ray3(
            new Vec3(0, 0, 4), new Vec3(0, 0, -1)
        )).orElseThrow();

        assertSame(panel, hit.node());
        assertEquals(new Vec3(0, 0, 2), hit.worldPoint());
        assertEquals(2.0, hit.distance(), 1.0e-9);
        assertEquals(0.5, hit.u(), 1.0e-9);
        assertEquals(0.5, hit.v(), 1.0e-9);
        scene.close();
    }

    @Test
    void rejectsBackFaceRay() {
        SpatialScene scene = new SpatialScene();
        scene.root().addChild(new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 2), Quaternion.IDENTITY, Vec3.ONE
            )));

        assertTrue(scene.hitTest(new Ray3(
            Vec3.ZERO, new Vec3(0, 0, 1)
        )).isEmpty());
        scene.close();
    }

    @Test
    void nearestSurfaceWins() {
        SpatialScene scene = new SpatialScene();
        SpatialNode nearest = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 4), Quaternion.IDENTITY, Vec3.ONE
            ));
        SpatialNode farther = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 2), Quaternion.IDENTITY, Vec3.ONE
            ));
        scene.root().addChild(farther).addChild(nearest);

        assertSame(nearest, scene.hitTest(new Ray3(
            new Vec3(0, 0, 6), new Vec3(0, 0, -1)
        )).orElseThrow().node());
        scene.close();
    }

    @Test
    void rejectsCustomSurfaceIntersectionThatIsNotOnTheRay() {
        SpatialScene scene = new SpatialScene();
        scene.root().addChild(new SpatialNode().setSurfaceGeometry(ray ->
            java.util.Optional.of(new SurfaceIntersection(
                new Vec3(10, 0, 0), 0.5, 0.5
            ))
        ));

        assertThrows(IllegalStateException.class, () -> scene.hitTest(
            new Ray3(Vec3.ZERO, new Vec3(0, 0, -1))
        ));
        scene.close();
    }

    @Test
    void preventsCyclesAndDisposesChildren() {
        SpatialNode parent = new SpatialNode();
        SpatialNode child = new SpatialNode();
        parent.addChild(child);

        assertThrows(IllegalArgumentException.class, () -> child.addChild(parent));
        parent.dispose();
        assertTrue(child.isDisposed());
        assertThrows(IllegalStateException.class, child::worldTransform);
    }

    @Test
    void composesNestedRotatedAndScaledNodeTransforms() {
        SpatialNode parent = new SpatialNode().setLocalTransform(new Transform3(
            new Vec3(10, 0, 0),
            Quaternion.axisAngle(new Vec3(0, 1, 0), Math.PI / 2),
            new Vec3(2, 2, 2)
        ));
        SpatialNode child = new SpatialNode().setLocalTransform(new Transform3(
            new Vec3(1, 0, 0), Quaternion.IDENTITY, Vec3.ONE
        ));
        parent.addChild(child);

        Vec3 worldPoint = child.worldTransform().transformPoint(new Vec3(0, 0, 1));
        assertEquals(12.0, worldPoint.x(), 1.0e-9);
        assertEquals(0.0, worldPoint.y(), 1.0e-9);
        assertEquals(-2.0, worldPoint.z(), 1.0e-9);
        parent.dispose();
    }

    @Test
    void reparentingDetachesFromPreviousParent() {
        SpatialNode firstParent = new SpatialNode().setLocalTransform(new Transform3(
            new Vec3(1, 0, 0), Quaternion.IDENTITY, Vec3.ONE
        ));
        SpatialNode secondParent = new SpatialNode().setLocalTransform(new Transform3(
            new Vec3(10, 0, 0), Quaternion.IDENTITY, Vec3.ONE
        ));
        SpatialNode child = new SpatialNode().setLocalTransform(new Transform3(
            new Vec3(2, 0, 0), Quaternion.IDENTITY, Vec3.ONE
        ));
        firstParent.addChild(child);
        assertEquals(new Vec3(3, 0, 0), child.worldTransform().translation());

        secondParent.addChild(child);
        assertTrue(firstParent.children().isEmpty());
        assertSame(secondParent, child.parent().orElseThrow());
        assertEquals(new Vec3(12, 0, 0), child.worldTransform().translation());
        firstParent.dispose();
        secondParent.dispose();
    }

    @Test
    void rejectsMutationAfterSceneClose() {
        SpatialScene scene = new SpatialScene();
        SpatialNode root = scene.root();
        scene.close();

        assertThrows(IllegalStateException.class, root::children);
        assertThrows(IllegalStateException.class, scene::root);
    }

    @Test
    void hiddenParentHidesDescendantsFromHitTesting() {
        SpatialScene scene = new SpatialScene();
        SpatialNode parent = new SpatialNode().setVisible(false);
        parent.addChild(new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 2), Quaternion.IDENTITY, Vec3.ONE
            )));
        scene.root().addChild(parent);

        assertTrue(scene.hitTest(new Ray3(
            new Vec3(0, 0, 4), new Vec3(0, 0, -1)
        )).isEmpty());
        scene.close();
    }
}
