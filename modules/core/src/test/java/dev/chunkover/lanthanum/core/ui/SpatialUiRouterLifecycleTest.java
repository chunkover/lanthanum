package dev.chunkover.lanthanum.core.ui;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.math.Quaternion;
import dev.chunkover.lanthanum.core.math.Ray3;
import dev.chunkover.lanthanum.core.math.Transform3;
import dev.chunkover.lanthanum.core.math.Vec3;
import dev.chunkover.lanthanum.core.scene.SpatialNode;
import dev.chunkover.lanthanum.core.scene.SpatialScene;
import dev.chunkover.lanthanum.core.ui.event.PointerButton;
import dev.chunkover.lanthanum.core.ui.event.PointerEventData;
import dev.chunkover.lanthanum.core.ui.event.UiEventType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SpatialUiRouterLifecycleTest {
    @Test
    void unregisterCancelsEveryButtonAndDistinctCaptureBeforeExitingHover() {
        SpatialScene scene = new SpatialScene();
        SpatialNode surface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 2), Quaternion.IDENTITY, Vec3.ONE
            ));
        scene.root().addChild(surface);

        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement pressed = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        UiElement capture = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        root.addChild(pressed).addChild(capture);

        List<PointerButton> cancelledButtons = new ArrayList<>();
        List<UiEventType> captureEvents = new ArrayList<>();
        List<UiEventType> pressedTerminalEvents = new ArrayList<>();
        pressed.addEventListener(UiEventType.POINTER_CANCEL, false, event ->
            cancelledButtons.add(((PointerEventData) event.payload()).button()));
        pressed.addEventListener(UiEventType.POINTER_EXIT, false,
            event -> pressedTerminalEvents.add(event.type()));
        capture.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> captureEvents.add(event.type()));
        capture.addEventListener(UiEventType.POINTER_EXIT, false,
            event -> captureEvents.add(event.type()));

        Ray3 ray = new Ray3(new Vec3(0, 0, 4), new Vec3(0, 0, -1));
        SpatialUiRouter router = new SpatialUiRouter();
        router.register(surface, root, 100, 100);
        assertTrue(router.press(scene, 91, ray, PointerButton.PRIMARY).isPresent());
        assertTrue(router.press(scene, 91, ray, PointerButton.SECONDARY).isPresent());
        assertTrue(router.capturePointer(91, capture));

        assertTrue(router.unregister(surface));

        assertEquals(2, cancelledButtons.size(),
            "unregister must cancel each held button independently");
        assertTrue(cancelledButtons.contains(PointerButton.PRIMARY));
        assertTrue(cancelledButtons.contains(PointerButton.SECONDARY));
        assertEquals(List.of(UiEventType.POINTER_CANCEL), captureEvents,
            "a distinct capture target must be cancelled exactly once and must not receive hover exit");
        assertEquals(List.of(UiEventType.POINTER_EXIT), pressedTerminalEvents,
            "the hovered press target must receive exit after its press cancellations");

        assertFalse(router.releasePointerCapture(91),
            "unregister must retire the pointer's capture state");
        assertFalse(router.cancel(91),
            "unregister must retire the complete pointer state");

        router.close();
        root.close();
        scene.close();
    }

    @Test
    void disposedUiRootIsRetiredOnNextSpatialSample() {
        SpatialScene scene = new SpatialScene();
        SpatialNode surface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 2), Quaternion.IDENTITY, Vec3.ONE
            ));
        scene.root().addChild(surface);

        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement pressed = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        UiElement capture = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        root.addChild(pressed).addChild(capture);

        List<UiEventType> eventsAfterDisposal = new ArrayList<>();
        for (UiEventType type : List.of(
            UiEventType.POINTER_CANCEL, UiEventType.POINTER_EXIT,
            UiEventType.POINTER_MOVE, UiEventType.DRAG_END, UiEventType.CLICK
        )) {
            pressed.addEventListener(type, false, event -> eventsAfterDisposal.add(event.type()));
            capture.addEventListener(type, false, event -> eventsAfterDisposal.add(event.type()));
        }

        Ray3 ray = new Ray3(new Vec3(0, 0, 4), new Vec3(0, 0, -1));
        SpatialUiRouter router = new SpatialUiRouter();
        router.register(surface, root, 100, 100);
        assertTrue(router.press(scene, 92, ray, PointerButton.PRIMARY).isPresent());
        assertTrue(router.capturePointer(92, capture));

        root.close();
        assertTrue(root.isDisposed());

        assertTrue(router.move(scene, 92, ray).isEmpty(),
            "a disposed root must no longer receive spatial pointer samples");
        assertFalse(router.releasePointerCapture(92),
            "the next sample must retire capture state for the disposed root");
        assertFalse(router.cancel(92),
            "the next sample must retire the disposed root's complete pointer state");
        assertTrue(eventsAfterDisposal.isEmpty(),
            "disposed elements must not receive terminal or subsequent pointer events");
        assertFalse(router.unregister(surface),
            "observing disposal must retire the stale surface registration");

        UiElement replacementRoot = new UiElement()
            .setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        replacementRoot.addChild(new UiElement().setBounds(new Bounds2(0, 0, 100, 100)));
        router.register(surface, replacementRoot, 100, 100);
        assertTrue(router.move(scene, 93, ray).isPresent(),
            "a disposed root's surface must be reusable with a new live root");

        router.close();
        replacementRoot.close();
        scene.close();
    }


    @Test
    void disposedChildRetiresItsPressAndCaptureWithoutRetiringSurface() {
        SpatialScene scene = new SpatialScene();
        SpatialNode surface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(
                new Vec3(0, 0, 2), Quaternion.IDENTITY, Vec3.ONE
            ));
        scene.root().addChild(surface);

        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement original = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        root.addChild(original);

        List<UiEventType> originalEvents = new ArrayList<>();
        for (UiEventType type : List.of(
            UiEventType.POINTER_UP, UiEventType.CLICK, UiEventType.DRAG_END
        )) {
            original.addEventListener(type, false, event -> originalEvents.add(event.type()));
        }

        Ray3 ray = new Ray3(new Vec3(0, 0, 4), new Vec3(0, 0, -1));
        SpatialUiRouter router = new SpatialUiRouter();
        router.register(surface, root, 100, 100);
        assertTrue(router.press(scene, 94, ray, PointerButton.PRIMARY).isPresent());
        assertTrue(router.capturePointer(94, original));

        original.close();
        assertTrue(original.isDisposed());

        assertTrue(router.move(scene, 94, ray).isPresent(),
            "disposing a child must not retire its still-live spatial surface");
        assertFalse(router.releasePointerCapture(94),
            "the next sample must discard capture to the disposed child");
        assertTrue(router.release(scene, 94, ray, PointerButton.PRIMARY).isPresent());
        assertTrue(originalEvents.isEmpty(),
            "a disposed press target must not receive up, click, or drag terminal events");

        UiElement replacement = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        root.addChild(replacement);
        assertTrue(router.press(scene, 94, ray, PointerButton.PRIMARY).isPresent());
        assertTrue(router.release(scene, 94, ray, PointerButton.PRIMARY).isPresent(),
            "the same surface must accept a fresh pointer sequence after child disposal");

        router.close();
        root.close();
        scene.close();
    }


}
