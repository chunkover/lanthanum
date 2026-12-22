package dev.chunkover.lanthanum.core.ui;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.math.Quaternion;
import dev.chunkover.lanthanum.core.math.Ray3;
import dev.chunkover.lanthanum.core.math.Transform3;
import dev.chunkover.lanthanum.core.math.Vec3;
import dev.chunkover.lanthanum.core.scene.SpatialNode;
import dev.chunkover.lanthanum.core.scene.SpatialScene;
import dev.chunkover.lanthanum.core.scene.SurfaceIntersection;
import dev.chunkover.lanthanum.core.ui.event.PointerButton;
import dev.chunkover.lanthanum.core.ui.event.PointerEventData;
import dev.chunkover.lanthanum.core.ui.event.UiEventType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Optional;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SpatialUiRouterTest {
    @Test
    void mapsWorldRayHitIntoLogicalUiCoordinatesAndDispatchesClick() {
        SpatialScene scene = new SpatialScene();
        SpatialNode surface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 2), Quaternion.IDENTITY, Vec3.ONE
            ));
        scene.root().addChild(surface);

        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 200, 100))
            .setHitTestEnabled(false);
        UiElement button = new UiElement().setBounds(new Bounds2(40, 15, 60, 35));
        root.addChild(button);
        List<UiEventType> events = new ArrayList<>();
        button.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add(event.type()));
        button.addEventListener(UiEventType.POINTER_UP, false,
            event -> events.add(event.type()));
        button.addEventListener(UiEventType.CLICK, false,
            event -> events.add(event.type()));
        button.addEventListener(UiEventType.POINTER_MOVE, false, event -> {
            PointerEventData data = (PointerEventData) event.payload();
            assertEquals(50.0, data.x(), 1.0e-9);
            assertEquals(25.0, data.y(), 1.0e-9);
        });

        try (SpatialUiRouter router = new SpatialUiRouter()) {
            router.register(surface, root, 200, 100);
            Ray3 ray = new Ray3(
                new Vec3(-0.5, 0.5, 4), new Vec3(0, 0, -1)
            );
            assertTrue(router.move(scene, 0, ray).isPresent());
            assertTrue(router.press(scene, 0, ray, PointerButton.PRIMARY).isPresent());
            assertTrue(router.release(scene, 0, ray, PointerButton.PRIMARY).isPresent());
        }

        assertEquals(List.of(
            UiEventType.POINTER_DOWN, UiEventType.POINTER_UP, UiEventType.CLICK
        ), events);
        root.close();
        scene.close();
    }

    @Test
    void mapsRotatedAndNonUniformlyScaledSurfaceHits() {
        SpatialScene scene = new SpatialScene();
        SpatialNode surface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(3, 0, 0),
                Quaternion.axisAngle(new Vec3(0, 1, 0), Math.PI / 2),
                new Vec3(2, 1, 1)
            ));
        scene.root().addChild(surface);

        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement button = new UiElement().setBounds(new Bounds2(70, 40, 80, 60));
        root.addChild(button);
        List<UiEventType> events = new ArrayList<>();
        button.addEventListener(UiEventType.POINTER_MOVE, false, event -> {
            PointerEventData data = (PointerEventData) event.payload();
            assertEquals(75.0, data.x(), 1.0e-8);
            assertEquals(50.0, data.y(), 1.0e-8);
            events.add(event.type());
        });

        try (SpatialUiRouter router = new SpatialUiRouter()) {
            router.register(surface, root, 100, 100);
            assertTrue(router.move(scene, 0, new Ray3(
                new Vec3(5, 0, -1), new Vec3(-1, 0, 0)
            )).isPresent());
        }

        assertEquals(List.of(UiEventType.POINTER_MOVE), events);
        root.close();
        scene.close();
    }

    @Test
    void routesCustomCurvedSurfaceCoordinatesWithoutFlatBounds() {
        SpatialScene scene = new SpatialScene();
        double radius = 2.0;
        double halfAngle = Math.PI / 4.0;
        SpatialNode curved = new SpatialNode().setSurfaceGeometry(localRay -> {
            double dx = localRay.direction().x();
            double dz = localRay.direction().z();
            double a = dx * dx + dz * dz;
            double b = 2.0 * (
                localRay.origin().x() * dx + localRay.origin().z() * dz
            );
            double c = localRay.origin().x() * localRay.origin().x()
                + localRay.origin().z() * localRay.origin().z() - radius * radius;
            double discriminant = b * b - 4.0 * a * c;
            if (a <= 1.0e-12 || discriminant < 0.0) return Optional.empty();

            double distance = (-b - Math.sqrt(discriminant)) / (2.0 * a);
            if (distance < 0.0) return Optional.empty();
            Vec3 point = localRay.pointAt(distance);
            if (point.z() <= 0.0 || point.y() < -1.0 || point.y() > 1.0) {
                return Optional.empty();
            }
            double angle = Math.atan2(point.x(), point.z());
            if (Math.abs(angle) > halfAngle) return Optional.empty();
            double u = (angle + halfAngle) / (2.0 * halfAngle);
            double v = (point.y() + 1.0) / 2.0;
            return Optional.of(new SurfaceIntersection(point, u, v));
        });
        scene.root().addChild(curved);

        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement button = new UiElement().setBounds(new Bounds2(45, 45, 55, 55));
        root.addChild(button);
        List<UiEventType> events = new ArrayList<>();
        button.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> events.add(event.type()));

        try (SpatialUiRouter router = new SpatialUiRouter()) {
            router.register(curved, root, 100, 100);
            Ray3 centerRay = new Ray3(new Vec3(0, 0, 5), new Vec3(0, 0, -1));
            assertTrue(router.move(scene, 0, centerRay).isPresent());
        }

        assertEquals(List.of(UiEventType.POINTER_MOVE), events);
        assertTrue(curved.surfaceBounds().isEmpty());
        root.close();
        scene.close();
    }

    @Test
    void nearestUnregisteredSurfaceOccludesRegisteredSurfaceBehindIt() {
        SpatialScene scene = new SpatialScene();
        SpatialNode background = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 1), Quaternion.IDENTITY, Vec3.ONE
            ));
        SpatialNode foreground = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 3), Quaternion.IDENTITY, Vec3.ONE
            ));
        scene.root().addChild(background).addChild(foreground);
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));

        try (SpatialUiRouter router = new SpatialUiRouter()) {
            router.register(background, root, 100, 100);
            assertTrue(router.move(scene, 0, new Ray3(
                new Vec3(0, 0, 5), new Vec3(0, 0, -1)
            )).isEmpty());
        }
        root.close();
        scene.close();
    }

    @Test
    void changingSurfaceCancelsPreviousPointerTarget() {
        SpatialScene scene = new SpatialScene();
        SpatialNode firstSurface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 4), Quaternion.IDENTITY, Vec3.ONE
            ));
        SpatialNode secondSurface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 2), Quaternion.IDENTITY, Vec3.ONE
            ));
        scene.root().addChild(firstSurface).addChild(secondSurface);

        UiElement firstRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement firstButton = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        firstRoot.addChild(firstButton);
        List<UiEventType> events = new ArrayList<>();
        firstButton.addEventListener(UiEventType.POINTER_EXIT, false,
            event -> events.add(event.type()));
        UiElement secondRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));

        try (SpatialUiRouter router = new SpatialUiRouter()) {
            router.register(firstSurface, firstRoot, 100, 100);
            router.register(secondSurface, secondRoot, 100, 100);
            Ray3 ray = new Ray3(new Vec3(0, 0, 6), new Vec3(0, 0, -1));
            router.move(scene, 0, ray);
            // Hide the previously active surface so the pointer moves to the next one.
            firstSurface.setVisible(false);
            router.move(scene, 0, ray);
        }

        assertEquals(List.of(UiEventType.POINTER_EXIT), events);
        firstRoot.close();
        secondRoot.close();
        scene.close();
    }
    @Test
    void rejectsLogicalSizeThatDoesNotMatchUiRootBounds() {
        SpatialNode surface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));

        try (SpatialUiRouter router = new SpatialUiRouter()) {
            assertThrows(IllegalArgumentException.class,
                () -> router.register(surface, root, 200, 100));
        }
        root.close();
        surface.dispose();
    }


    @Test
    void replacingRegisteredUiRootCancelsActivePointerSequence() {
        SpatialScene scene = new SpatialScene();
        SpatialNode surface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 2), Quaternion.IDENTITY, Vec3.ONE
            ));
        scene.root().addChild(surface);

        UiElement oldRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement oldButton = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        oldRoot.addChild(oldButton);
        UiElement newRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        List<UiEventType> events = new ArrayList<>();
        oldButton.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add(event.type()));
        oldButton.addEventListener(UiEventType.POINTER_EXIT, false,
            event -> events.add(event.type()));
        Ray3 ray = new Ray3(new Vec3(0, 0, 4), new Vec3(0, 0, -1));

        try (SpatialUiRouter router = new SpatialUiRouter()) {
            router.register(surface, oldRoot, 100, 100);
            router.press(scene, 31, ray, PointerButton.PRIMARY);
            router.register(surface, newRoot, 100, 100);
            assertTrue(router.press(scene, 31, ray, PointerButton.PRIMARY).isPresent());
        }

        assertEquals(List.of(
            UiEventType.POINTER_EXIT,
            UiEventType.POINTER_CANCEL
        ), events);
        oldRoot.close();
        newRoot.close();
        scene.close();
    }

    @Test
    void reentrantSurfaceMoveSupersedesOuterSurfaceTransition() {
        SpatialScene scene = new SpatialScene();
        SpatialNode oldSurface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 4), Quaternion.IDENTITY, Vec3.ONE
            ));
        SpatialNode nextSurface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 2), Quaternion.IDENTITY, Vec3.ONE
            ));
        scene.root().addChild(oldSurface).addChild(nextSurface);

        UiElement oldRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement oldButton = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        oldRoot.addChild(oldButton);
        UiElement nextRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement nextButton = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        nextRoot.addChild(nextButton);
        List<UiEventType> nextEvents = new ArrayList<>();
        nextButton.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> nextEvents.add(event.type()));
        SpatialUiRouter[] holder = new SpatialUiRouter[1];
        Ray3 ray = new Ray3(new Vec3(0, 0, 6), new Vec3(0, 0, -1));
        oldButton.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            oldSurface.setVisible(false);
            assertTrue(holder[0].move(scene, 44, ray).isPresent());
        });

        try (SpatialUiRouter router = new SpatialUiRouter()) {
            holder[0] = router;
            router.register(oldSurface, oldRoot, 100, 100);
            router.register(nextSurface, nextRoot, 100, 100);
            assertTrue(router.press(scene, 44, ray, PointerButton.PRIMARY).isPresent());
            oldSurface.setVisible(false);
            assertTrue(router.move(scene, 44, ray).isEmpty());
            assertTrue(router.move(scene, 44, ray).isPresent());
        }

        assertFalse(nextEvents.isEmpty());
        oldRoot.close();
        nextRoot.close();
        scene.close();
    }

    @Test
    void reentrantRegistrationSupersedesOuterSurfaceReplacement() {
        SpatialScene scene = new SpatialScene();
        SpatialNode surface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 2), Quaternion.IDENTITY, Vec3.ONE
            ));
        scene.root().addChild(surface);

        UiElement oldRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement oldButton = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        oldRoot.addChild(oldButton);
        UiElement outerRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement nestedRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement nestedButton = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        nestedRoot.addChild(nestedButton);
        List<UiEventType> nestedEvents = new ArrayList<>();
        nestedButton.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> nestedEvents.add(event.type()));
        SpatialUiRouter[] holder = new SpatialUiRouter[1];
        Ray3 ray = new Ray3(new Vec3(0, 0, 4), new Vec3(0, 0, -1));
        oldButton.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> holder[0].register(surface, nestedRoot, 100, 100));

        try (SpatialUiRouter router = new SpatialUiRouter()) {
            holder[0] = router;
            router.register(surface, oldRoot, 100, 100);
            router.press(scene, 45, ray, PointerButton.PRIMARY);
            router.register(surface, outerRoot, 100, 100);
            assertTrue(router.move(scene, 45, ray).isPresent());
        }

        assertFalse(nestedEvents.isEmpty());
        oldRoot.close();
        outerRoot.close();
        nestedRoot.close();
        scene.close();
    }

    @Test
    void nestedPointerRoutePreventsPendingSurfaceReplacementFromOrphaningIt() {
        SpatialScene scene = new SpatialScene();
        SpatialNode surface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 2), Quaternion.IDENTITY, Vec3.ONE
            ));
        scene.root().addChild(surface);

        UiElement oldRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement oldButton = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        oldRoot.addChild(oldButton);
        UiElement replacementRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement replacementButton = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        replacementRoot.addChild(replacementButton);
        List<UiEventType> oldEvents = new ArrayList<>();
        List<UiEventType> replacementEvents = new ArrayList<>();
        oldButton.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> oldEvents.add(event.type()));
        replacementButton.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> replacementEvents.add(event.type()));
        SpatialUiRouter[] holder = new SpatialUiRouter[1];
        Ray3 ray = new Ray3(new Vec3(0, 0, 4), new Vec3(0, 0, -1));
        oldButton.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> assertTrue(holder[0].move(scene, 46, ray).isPresent()));

        try (SpatialUiRouter router = new SpatialUiRouter()) {
            holder[0] = router;
            router.register(surface, oldRoot, 100, 100);
            router.press(scene, 46, ray, PointerButton.PRIMARY);
            router.register(surface, replacementRoot, 100, 100);
            assertTrue(router.move(scene, 46, ray).isPresent());
        }

        assertFalse(oldEvents.isEmpty());
        assertTrue(replacementEvents.isEmpty());
        oldRoot.close();
        replacementRoot.close();
        scene.close();
    }

    @Test
    void reentrantRegistrationDuringUnregisterCancellationSurvivesOldTeardown() {
        SpatialScene scene = new SpatialScene();
        SpatialNode surface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 2), Quaternion.IDENTITY, Vec3.ONE
            ));
        scene.root().addChild(surface);

        UiElement oldRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement oldButton = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        oldRoot.addChild(oldButton);
        UiElement replacementRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement replacementButton = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        replacementRoot.addChild(replacementButton);

        List<UiEventType> replacementEvents = new ArrayList<>();
        replacementButton.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> replacementEvents.add(event.type()));
        SpatialUiRouter[] holder = new SpatialUiRouter[1];
        boolean[] replacementStarted = {false};
        int[] cancellationCount = {0};
        Ray3 ray = new Ray3(new Vec3(0, 0, 4), new Vec3(0, 0, -1));
        oldButton.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            cancellationCount[0]++;
            if (replacementStarted[0]) return;
            replacementStarted[0] = true;
            holder[0].register(surface, replacementRoot, 100, 100);
            assertTrue(holder[0].move(scene, 49, ray).isPresent());
        });

        try (SpatialUiRouter router = new SpatialUiRouter()) {
            holder[0] = router;
            router.register(surface, oldRoot, 100, 100);
            assertTrue(router.press(scene, 47, ray, PointerButton.PRIMARY).isPresent());
            assertTrue(router.press(scene, 48, ray, PointerButton.PRIMARY).isPresent());

            assertTrue(router.unregister(surface));
            assertEquals(2, cancellationCount[0],
                "unregister must still cancel every pointer from its initial snapshot");
            assertTrue(router.move(scene, 49, ray).isPresent(),
                "the registration and pointer created by a cancellation callback remain live");
        }

        assertFalse(replacementEvents.isEmpty(),
            "the reentrant route must reach the replacement root");
        oldRoot.close();
        replacementRoot.close();
        scene.close();
    }

    @Test
    void unregisterPreservesPointerReentrantlyRoutedToAnotherSurface() {
        SpatialScene scene = new SpatialScene();
        SpatialNode oldSurface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 3), Quaternion.IDENTITY, Vec3.ONE
            ));
        SpatialNode nextSurface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 1), Quaternion.IDENTITY, Vec3.ONE
            ));
        scene.root().addChild(oldSurface).addChild(nextSurface);

        UiElement oldRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement oldButton = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        oldRoot.addChild(oldButton);
        UiElement nextRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement nextButton = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        nextRoot.addChild(nextButton);

        List<UiEventType> nextEvents = new ArrayList<>();
        nextButton.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> nextEvents.add(event.type()));
        SpatialUiRouter[] holder = new SpatialUiRouter[1];
        int[] oldCancellationCount = {0};
        Ray3 ray = new Ray3(new Vec3(0, 0, 5), new Vec3(0, 0, -1));
        oldButton.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            oldCancellationCount[0]++;
            if (oldCancellationCount[0] == 1) {
                oldSurface.setVisible(false);
                assertTrue(holder[0].move(scene, 51, ray).isPresent(),
                    "the cancellation callback routes pointer 51 to the other surface");
            }
        });

        try (SpatialUiRouter router = new SpatialUiRouter()) {
            holder[0] = router;
            router.register(oldSurface, oldRoot, 100, 100);
            router.register(nextSurface, nextRoot, 100, 100);
            assertTrue(router.press(scene, 51, ray, PointerButton.PRIMARY).isPresent());
            assertTrue(router.press(scene, 52, ray, PointerButton.PRIMARY).isPresent());

            assertTrue(router.unregister(oldSurface));
            assertEquals(2, oldCancellationCount[0],
                "the other pointer from the original surface must still be cancelled");
            assertTrue(router.move(scene, 51, ray).isPresent(),
                "old unregister teardown must not cancel the pointer's new surface stream");
        }

        assertFalse(nextEvents.isEmpty(),
            "the pointer rerouted during cancellation must remain on the next root");
        oldRoot.close();
        nextRoot.close();
        scene.close();
    }

    @Test
    void unregisterContinuesCancellingEveryPointerWhenCancellationListenersThrow() {
        SpatialScene scene = new SpatialScene();
        SpatialNode surface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 2), Quaternion.IDENTITY, Vec3.ONE
            ));
        scene.root().addChild(surface);

        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement button = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        root.addChild(button);
        int[] cancellationCount = {0};
        button.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            cancellationCount[0]++;
            throw new IllegalStateException("intentional cancellation listener failure");
        });
        Ray3 ray = new Ray3(new Vec3(0, 0, 4), new Vec3(0, 0, -1));

        try (SpatialUiRouter router = new SpatialUiRouter()) {
            router.register(surface, root, 100, 100);
            assertTrue(router.press(scene, 61, ray, PointerButton.PRIMARY).isPresent());
            assertTrue(router.press(scene, 62, ray, PointerButton.PRIMARY).isPresent());

            IllegalStateException failure = assertThrows(
                IllegalStateException.class, () -> router.unregister(surface));
            assertEquals(2, cancellationCount[0],
                "a failure for one pointer must not prevent cancellation of the other");
            assertEquals(1, failure.getSuppressed().length,
                "the unregister failure must retain the cancellation failure from the other pointer");
            assertFalse(router.unregister(surface),
                "the surface registration must be removed even when cancellation reports failure");
        }

        root.close();
        scene.close();
    }

    @Test
    void unregisterAggregatesFailuresWithoutCancellingReentrantlyRoutedPointer() {
        SpatialScene scene = new SpatialScene();
        SpatialNode oldSurface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 3), Quaternion.IDENTITY, Vec3.ONE
            ));
        SpatialNode nextSurface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 1), Quaternion.IDENTITY, Vec3.ONE
            ));
        scene.root().addChild(oldSurface).addChild(nextSurface);

        UiElement oldRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement oldButton = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        oldRoot.addChild(oldButton);
        UiElement nextRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement nextButton = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        nextRoot.addChild(nextButton);

        SpatialUiRouter[] holder = new SpatialUiRouter[1];
        int[] cancellationCount = {0};
        int[] nextMoveCount = {0};
        Ray3 ray = new Ray3(new Vec3(0, 0, 5), new Vec3(0, 0, -1));
        nextButton.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> nextMoveCount[0]++);
        oldButton.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            cancellationCount[0]++;
            if (cancellationCount[0] == 1) {
                oldSurface.setVisible(false);
                assertTrue(holder[0].move(scene, 63, ray).isPresent(),
                    "the callback must route a new pointer to the next surface");
            }
            throw new IllegalStateException("intentional cancellation listener failure");
        });

        try (SpatialUiRouter router = new SpatialUiRouter()) {
            holder[0] = router;
            router.register(oldSurface, oldRoot, 100, 100);
            router.register(nextSurface, nextRoot, 100, 100);
            assertTrue(router.press(scene, 61, ray, PointerButton.PRIMARY).isPresent());
            assertTrue(router.press(scene, 62, ray, PointerButton.PRIMARY).isPresent());

            IllegalStateException failure = assertThrows(
                IllegalStateException.class, () -> router.unregister(oldSurface));
            assertEquals(2, cancellationCount[0],
                "both pointers from the original unregister snapshot must be cancelled");
            assertEquals(1, failure.getSuppressed().length,
                "the second pointer's cancellation failure must be retained");
            assertTrue(router.move(scene, 63, ray).isPresent(),
                "unregister must not cancel a pointer created by a cancellation callback");
        }

        assertTrue(nextMoveCount[0] > 0,
            "the reentrant pointer must be delivered to the next surface root");
        oldRoot.close();
        nextRoot.close();
        scene.close();
    }


    @Test
    void closeClearsSpatialStateAndContinuesAfterCancellationFailures() {
        SpatialScene scene = new SpatialScene();
        SpatialNode surface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 2), Quaternion.IDENTITY, Vec3.ONE
            ));
        scene.root().addChild(surface);

        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement button = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        root.addChild(button);
        int[] cancellationCount = {0};
        button.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            cancellationCount[0]++;
            throw new IllegalStateException("intentional close cancellation failure");
        });
        Ray3 ray = new Ray3(new Vec3(0, 0, 4), new Vec3(0, 0, -1));
        SpatialUiRouter router = new SpatialUiRouter();
        router.register(surface, root, 100, 100);
        assertTrue(router.press(scene, 71, ray, PointerButton.PRIMARY).isPresent());
        assertTrue(router.press(scene, 72, ray, PointerButton.PRIMARY).isPresent());

        IllegalStateException failure = assertThrows(IllegalStateException.class, router::close);
        assertEquals("intentional close cancellation failure", failure.getMessage());
        assertEquals(2, cancellationCount[0],
            "close must continue cancelling every active pointer after listener failures");
        assertDoesNotThrow(router::close, "close remains idempotent after reporting listener failure");
        assertThrows(IllegalStateException.class, () -> router.move(scene, 71, ray),
            "closed spatial routers must reject further routing");

        root.close();
        scene.close();
    }


    @Test
    void closeRejectsReentrantSpatialRoutingFromCancellationListeners() {
        SpatialScene scene = new SpatialScene();
        SpatialNode surface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 2), Quaternion.IDENTITY, Vec3.ONE
            ));
        scene.root().addChild(surface);

        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement button = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        root.addChild(button);
        Ray3 ray = new Ray3(new Vec3(0, 0, 4), new Vec3(0, 0, -1));
        SpatialUiRouter router = new SpatialUiRouter();
        router.register(surface, root, 100, 100);
        assertTrue(router.press(scene, 73, ray, PointerButton.PRIMARY).isPresent());

        int[] cancellationCount = {0};
        button.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            cancellationCount[0]++;
            assertThrows(IllegalStateException.class, () -> router.move(scene, 73, ray),
                "close must reject routing attempted reentrantly by cancellation listeners");
        });

        assertDoesNotThrow(router::close);
        assertEquals(1, cancellationCount[0]);
        assertDoesNotThrow(router::close);

        root.close();
        scene.close();
    }


    @Test
    void replacingUiRootPublishesReplacementAfterCancellationListenerFailure() {
        SpatialScene scene = new SpatialScene();
        SpatialNode surface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 2), Quaternion.IDENTITY, Vec3.ONE
            ));
        scene.root().addChild(surface);

        UiElement oldRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement oldButton = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        oldRoot.addChild(oldButton);
        UiElement replacementRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement replacementButton = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        replacementRoot.addChild(replacementButton);
        int[] cancellationCount = {0};
        int[] replacementPressCount = {0};
        oldButton.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            cancellationCount[0]++;
            throw new IllegalStateException("intentional replacement cancellation failure");
        });
        replacementButton.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> replacementPressCount[0]++);
        Ray3 ray = new Ray3(new Vec3(0, 0, 4), new Vec3(0, 0, -1));

        try (SpatialUiRouter router = new SpatialUiRouter()) {
            router.register(surface, oldRoot, 100, 100);
            assertTrue(router.press(scene, 74, ray, PointerButton.PRIMARY).isPresent());

            IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> router.register(surface, replacementRoot, 100, 100));
            assertEquals("intentional replacement cancellation failure", failure.getMessage());
            assertEquals(1, cancellationCount[0]);

            assertTrue(router.press(scene, 74, ray, PointerButton.PRIMARY).isPresent());
            assertEquals(1, replacementPressCount[0],
                "the replacement must be published even when old-root cancellation reports failure");
        }

        oldRoot.close();
        replacementRoot.close();
        scene.close();
    }


    @Test
    void unregisterDuringReplacementCancellationPreventsStaleReplacementPublication() {
        SpatialScene scene = new SpatialScene();
        SpatialNode surface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 2), Quaternion.IDENTITY, Vec3.ONE
            ));
        scene.root().addChild(surface);

        UiElement oldRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement oldButton = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        oldRoot.addChild(oldButton);
        UiElement replacementRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        SpatialUiRouter router = new SpatialUiRouter();
        router.register(surface, oldRoot, 100, 100);
        Ray3 ray = new Ray3(new Vec3(0, 0, 4), new Vec3(0, 0, -1));
        assertTrue(router.press(scene, 75, ray, PointerButton.PRIMARY).isPresent());

        int[] unregisterCount = {0};
        oldButton.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            unregisterCount[0]++;
            assertTrue(router.unregister(surface),
                "the cancellation callback must be able to supersede the pending replacement");
        });

        router.register(surface, replacementRoot, 100, 100);
        assertEquals(1, unregisterCount[0]);
        assertTrue(router.press(scene, 75, ray, PointerButton.PRIMARY).isEmpty(),
            "the outer replacement must not resurrect a registration removed reentrantly");

        router.close();
        oldRoot.close();
        replacementRoot.close();
        scene.close();
    }


    @Test
    void reentrantUnregisterCancelsAllPointersBeforeSupersedingReplacement() {
        SpatialScene scene = new SpatialScene();
        SpatialNode surface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 2), Quaternion.IDENTITY, Vec3.ONE
            ));
        scene.root().addChild(surface);

        UiElement oldRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement oldButton = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        oldRoot.addChild(oldButton);
        UiElement replacementRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        SpatialUiRouter router = new SpatialUiRouter();
        router.register(surface, oldRoot, 100, 100);
        Ray3 ray = new Ray3(new Vec3(0, 0, 4), new Vec3(0, 0, -1));
        assertTrue(router.press(scene, 76, ray, PointerButton.PRIMARY).isPresent());
        assertTrue(router.press(scene, 77, ray, PointerButton.PRIMARY).isPresent());

        int[] cancellationCount = {0};
        boolean[] unregisterAttempted = {false};
        oldButton.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            cancellationCount[0]++;
            if (!unregisterAttempted[0]) {
                unregisterAttempted[0] = true;
                assertTrue(router.unregister(surface),
                    "the first cancellation callback must supersede the pending replacement");
            }
        });

        router.register(surface, replacementRoot, 100, 100);
        assertEquals(2, cancellationCount[0],
            "reentrant unregister must cancel every pointer from the original registration");
        assertTrue(router.press(scene, 76, ray, PointerButton.PRIMARY).isEmpty());
        assertTrue(router.press(scene, 77, ray, PointerButton.PRIMARY).isEmpty(),
            "the superseded replacement must not be published after nested unregister");

        router.close();
        oldRoot.close();
        replacementRoot.close();
        scene.close();
    }

    @Test
    void reentrantUnregisterFailureStillPreventsReplacementAndPropagatesOuterFailure() {
        SpatialScene scene = new SpatialScene();
        SpatialNode surface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 2), Quaternion.IDENTITY, Vec3.ONE
            ));
        scene.root().addChild(surface);

        UiElement oldRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement oldButton = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        oldRoot.addChild(oldButton);
        UiElement replacementRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        SpatialUiRouter router = new SpatialUiRouter();
        router.register(surface, oldRoot, 100, 100);
        Ray3 ray = new Ray3(new Vec3(0, 0, 4), new Vec3(0, 0, -1));
        assertTrue(router.press(scene, 78, ray, PointerButton.PRIMARY).isPresent());
        assertTrue(router.press(scene, 79, ray, PointerButton.PRIMARY).isPresent());

        int[] cancellationCount = {0};
        boolean[] unregisterAttempted = {false};
        oldButton.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            cancellationCount[0]++;
            if (!unregisterAttempted[0]) {
                unregisterAttempted[0] = true;
                assertTrue(router.unregister(surface),
                    "the first callback must remove the registration reentrantly");
                throw new IllegalStateException("outer cancellation callback failure");
            }
        });

        IllegalStateException failure = assertThrows(IllegalStateException.class,
            () -> router.register(surface, replacementRoot, 100, 100));
        assertEquals("outer cancellation callback failure", failure.getMessage());
        assertEquals(2, cancellationCount[0],
            "nested unregister must cancel the remaining pointer before the outer failure propagates");
        assertTrue(router.press(scene, 78, ray, PointerButton.PRIMARY).isEmpty());
        assertTrue(router.press(scene, 79, ray, PointerButton.PRIMARY).isEmpty(),
            "a failed, superseded replacement must not restore the removed registration");

        router.close();
        oldRoot.close();
        replacementRoot.close();
        scene.close();
    }

    @Test
    void nestedUnregisterCancellationFailurePropagatesWithoutPublishingReplacement() {
        SpatialScene scene = new SpatialScene();
        SpatialNode surface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 2), Quaternion.IDENTITY, Vec3.ONE
            ));
        scene.root().addChild(surface);

        UiElement oldRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement oldButton = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        oldRoot.addChild(oldButton);
        UiElement replacementRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        SpatialUiRouter router = new SpatialUiRouter();
        router.register(surface, oldRoot, 100, 100);
        Ray3 ray = new Ray3(new Vec3(0, 0, 4), new Vec3(0, 0, -1));
        assertTrue(router.press(scene, 80, ray, PointerButton.PRIMARY).isPresent());
        assertTrue(router.press(scene, 81, ray, PointerButton.PRIMARY).isPresent());

        int[] cancellationCount = {0};
        boolean[] unregisterAttempted = {false};
        oldButton.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            cancellationCount[0]++;
            if (!unregisterAttempted[0]) {
                unregisterAttempted[0] = true;
                assertTrue(router.unregister(surface),
                    "the first callback must initiate nested unregister");
            } else {
                throw new IllegalStateException("nested pointer cancellation failure");
            }
        });

        IllegalStateException failure = assertThrows(IllegalStateException.class,
            () -> router.register(surface, replacementRoot, 100, 100));
        assertEquals("nested pointer cancellation failure", failure.getMessage());
        assertEquals(2, cancellationCount[0],
            "nested unregister must notify the remaining pointer before propagating its failure");
        assertTrue(router.press(scene, 80, ray, PointerButton.PRIMARY).isEmpty());
        assertTrue(router.press(scene, 81, ray, PointerButton.PRIMARY).isEmpty(),
            "the replacement must remain unpublished after nested cancellation fails");

        router.close();
        oldRoot.close();
        replacementRoot.close();
        scene.close();
    }

    @Test
    void reentrantCloseDuringReplacementCancellationPreventsReplacementPublication() {
        SpatialScene scene = new SpatialScene();
        SpatialNode surface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 2), Quaternion.IDENTITY, Vec3.ONE
            ));
        scene.root().addChild(surface);

        UiElement oldRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement oldButton = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        oldRoot.addChild(oldButton);
        UiElement replacementRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        SpatialUiRouter router = new SpatialUiRouter();
        router.register(surface, oldRoot, 100, 100);
        Ray3 ray = new Ray3(new Vec3(0, 0, 4), new Vec3(0, 0, -1));
        assertTrue(router.press(scene, 82, ray, PointerButton.PRIMARY).isPresent());
        assertTrue(router.press(scene, 83, ray, PointerButton.PRIMARY).isPresent());

        int[] cancellationCount = {0};
        oldButton.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            cancellationCount[0]++;
            if (cancellationCount[0] == 1) router.close();
        });

        assertDoesNotThrow(() -> router.register(surface, replacementRoot, 100, 100),
            "the in-progress replacement must tolerate reentrant router close");
        assertEquals(2, cancellationCount[0],
            "close must cancel the remaining pointer while the first cancellation is dispatching");
        assertThrows(IllegalStateException.class,
            () -> router.press(scene, 82, ray, PointerButton.PRIMARY),
            "the outer replacement must not reopen or republish state after close");
        assertDoesNotThrow(router::close, "reentrant close remains idempotent");

        oldRoot.close();
        replacementRoot.close();
        scene.close();
    }

    @Test
    void reentrantCloseFailureDuringReplacementStillLeavesRouterClosed() {
        SpatialScene scene = new SpatialScene();
        SpatialNode surface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 2), Quaternion.IDENTITY, Vec3.ONE
            ));
        scene.root().addChild(surface);

        UiElement oldRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement oldButton = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        oldRoot.addChild(oldButton);
        UiElement replacementRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        SpatialUiRouter router = new SpatialUiRouter();
        router.register(surface, oldRoot, 100, 100);
        Ray3 ray = new Ray3(new Vec3(0, 0, 4), new Vec3(0, 0, -1));
        assertTrue(router.press(scene, 84, ray, PointerButton.PRIMARY).isPresent());
        assertTrue(router.press(scene, 85, ray, PointerButton.PRIMARY).isPresent());

        int[] cancellationCount = {0};
        boolean[] closeAttempted = {false};
        oldButton.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            cancellationCount[0]++;
            if (!closeAttempted[0]) {
                closeAttempted[0] = true;
                router.close();
                throw new IllegalStateException("replacement cancellation failed after close");
            }
        });

        IllegalStateException failure = assertThrows(IllegalStateException.class,
            () -> router.register(surface, replacementRoot, 100, 100));
        assertEquals("replacement cancellation failed after close", failure.getMessage());
        assertEquals(2, cancellationCount[0],
            "reentrant close must finish cancelling the remaining pointer despite the callback failure");
        assertThrows(IllegalStateException.class,
            () -> router.press(scene, 84, ray, PointerButton.PRIMARY));
        assertThrows(IllegalStateException.class,
            () -> router.press(scene, 85, ray, PointerButton.PRIMARY));
        assertDoesNotThrow(router::close, "close must remain idempotent after a callback failure");

        oldRoot.close();
        replacementRoot.close();
        scene.close();
    }

}
