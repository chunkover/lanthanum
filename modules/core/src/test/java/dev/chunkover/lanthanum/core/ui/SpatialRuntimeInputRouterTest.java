package dev.chunkover.lanthanum.core.ui;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.math.Quaternion;
import dev.chunkover.lanthanum.core.math.Ray3;
import dev.chunkover.lanthanum.core.math.Transform3;
import dev.chunkover.lanthanum.core.math.Vec3;
import dev.chunkover.lanthanum.core.placement.PlacementContext;
import dev.chunkover.lanthanum.core.placement.WorldPlacement;
import dev.chunkover.lanthanum.core.runtime.SpatialInstance;
import dev.chunkover.lanthanum.core.runtime.SpatialRuntime;
import dev.chunkover.lanthanum.core.scene.SpatialNode;
import dev.chunkover.lanthanum.core.ui.event.PointerButton;
import dev.chunkover.lanthanum.core.ui.event.PointerEventData;
import dev.chunkover.lanthanum.core.ui.event.PointerInputQueue;
import dev.chunkover.lanthanum.core.ui.event.PointerInputQueue.PointerInputEvent;
import dev.chunkover.lanthanum.core.ui.event.PointerSource;
import dev.chunkover.lanthanum.core.ui.event.UiEventType;
import dev.chunkover.lanthanum.core.ui.widget.UiButton;
import dev.chunkover.lanthanum.core.ui.layout.Size2;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class SpatialRuntimeInputRouterTest {

    @Test
    void pointerPressRequestsFocusBeforePointerDownHandlersRun() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement pressed = new UiElement().setBounds(new Bounds2(40, 40, 60, 60))
            .setFocusable(true);
        UiElement redirected = new UiElement().setFocusable(true);
        root.addChild(pressed).addChild(redirected);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        Ray3 ray = new Ray3(new Vec3(0, 0, 2), new Vec3(0, 0, -1));
        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime);
             SpatialRuntimeInputRouter router =
                 new SpatialRuntimeInputRouter(runtime, focus::requestFocus)) {
            // The default focus is installed before POINTER_DOWN. A handler
            // may then deliberately transfer focus to another element.
            pressed.addEventListener(UiEventType.POINTER_DOWN, false, event -> {
                assertSame(pressed, focus.focused().orElseThrow());
                assertTrue(focus.requestFocus(redirected));
            });
            assertTrue(router.update(Optional.of(ray), Set.of(PointerButton.PRIMARY)));
            assertSame(redirected, focus.focused().orElseThrow());
        }

        runtime.close();
        root.close();
    }

    @Test
    void pointerPressOnNonFocusableElementPreservesKeyboardFocus() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement focused = new UiElement().setFocusable(true);
        UiElement nonFocusable = new UiElement().setBounds(new Bounds2(40, 40, 60, 60));
        root.addChild(focused).addChild(nonFocusable);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        Ray3 ray = new Ray3(new Vec3(0, 0, 2), new Vec3(0, 0, -1));
        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime);
             SpatialRuntimeInputRouter router =
                 new SpatialRuntimeInputRouter(runtime, focus::requestFocus)) {
            assertTrue(focus.requestFocus(focused));
            assertTrue(router.update(Optional.of(ray), Set.of(PointerButton.PRIMARY)));
            assertSame(focused, focus.focused().orElseThrow());
        }

        runtime.close();
        root.close();
    }

    @Test
    void routesPointerAcrossRuntimeAndSynthesizesButtonClick() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        SpatialNode surface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        UiElement root = new UiElement()
            .setBounds(new Bounds2(0, 0, 200, 100))
            .setHitTestEnabled(false);
        AtomicInteger clicks = new AtomicInteger();
        UiButton button = new UiButton("activate", new Size2(20, 20));
        button.setBounds(new Bounds2(40, 15, 60, 35));
        button.setOnClick(clicks::incrementAndGet);
        root.addChild(button);
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        Ray3 ray = new Ray3(new Vec3(-0.5, 0.5, 2), new Vec3(0, 0, -1));
        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            router.update(Optional.of(ray), PointerButton.PRIMARY);
            router.update(Optional.of(ray), PointerButton.NONE);
            assertEquals(1, clicks.get());
            router.update(Optional.empty(), PointerButton.NONE);
        }

        runtime.close();
        root.close();
    }

    @Test
    void queuedPressAndReleaseBetweenTicksAreBothDispatchedInOrder() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        SpatialNode surface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        UiElement root = new UiElement()
            .setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiButton button = new UiButton("queued", new Size2(20, 20));
        button.setBounds(new Bounds2(40, 40, 60, 60));
        AtomicInteger clicks = new AtomicInteger();
        List<UiEventType> transitions = new ArrayList<>();
        button.setOnClick(clicks::incrementAndGet);
        button.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> transitions.add(UiEventType.POINTER_DOWN));
        button.addEventListener(UiEventType.POINTER_UP, false,
            event -> transitions.add(UiEventType.POINTER_UP));
        root.addChild(button);
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        Ray3 ray = new Ray3(new Vec3(0, 0, 2), new Vec3(0, 0, -1));
        PointerInputQueue queue = new PointerInputQueue();
        queue.enqueue(PointerInputEvent.Type.PRESS, 0, PointerSource.MOUSE,
            Optional.of(ray), PointerButton.PRIMARY);
        queue.enqueue(PointerInputEvent.Type.RELEASE, 0, PointerSource.MOUSE,
            Optional.of(ray), PointerButton.PRIMARY);

        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            assertEquals(2, router.processQueuedInput(queue));
            assertTrue(queue.isEmpty());
            assertEquals(List.of(UiEventType.POINTER_DOWN, UiEventType.POINTER_UP), transitions);
            assertEquals(1, clicks.get());
            assertEquals(0, router.processQueuedInput(queue));
        }

        runtime.close();
        root.close();
    }

    @Test
    void queuedPointersRemainIndependentAndCancellationEndsSourceOwnership() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        SpatialNode surface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        UiElement root = new UiElement()
            .setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiButton button = new UiButton("multi-pointer-queued", new Size2(20, 20));
        button.setBounds(new Bounds2(40, 40, 60, 60));
        AtomicInteger clicks = new AtomicInteger();
        List<UiEventType> events = new ArrayList<>();
        button.setOnClick(clicks::incrementAndGet);
        for (UiEventType type : List.of(
            UiEventType.POINTER_DOWN, UiEventType.POINTER_UP, UiEventType.POINTER_CANCEL
        )) {
            button.addEventListener(type, false, event -> events.add(type));
        }
        root.addChild(button);
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        Ray3 ray = new Ray3(new Vec3(0, 0, 2), new Vec3(0, 0, -1));
        PointerInputQueue queue = new PointerInputQueue();
        queue.enqueue(PointerInputEvent.Type.PRESS, 21, PointerSource.MOUSE,
            Optional.of(ray), PointerButton.PRIMARY);
        queue.enqueue(PointerInputEvent.Type.PRESS, 22, PointerSource.CONTROLLER,
            Optional.of(ray), PointerButton.SECONDARY);
        queue.enqueue(PointerInputEvent.Type.CANCEL, 21, PointerSource.MOUSE,
            Optional.empty(), PointerButton.NONE);
        queue.enqueue(PointerInputEvent.Type.RELEASE, 22, PointerSource.CONTROLLER,
            Optional.of(ray), PointerButton.SECONDARY);
        queue.enqueue(PointerInputEvent.Type.PRESS, 21, PointerSource.PEN,
            Optional.of(ray), PointerButton.PRIMARY);
        queue.enqueue(PointerInputEvent.Type.RELEASE, 21, PointerSource.PEN,
            Optional.of(ray), PointerButton.PRIMARY);

        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            assertEquals(6, router.processQueuedInput(queue));
            assertTrue(queue.isEmpty());
        }

        assertEquals(2, clicks.get());
        assertEquals(List.of(
            UiEventType.POINTER_DOWN,
            UiEventType.POINTER_DOWN,
            UiEventType.POINTER_CANCEL,
            UiEventType.POINTER_UP,
            UiEventType.POINTER_DOWN,
            UiEventType.POINTER_UP
        ), events);

        runtime.close();
        root.close();
    }

    @Test
    void queuedRayLossCancelsAnActivePressBeforeLaterRelease() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        SpatialNode surface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        UiElement root = new UiElement()
            .setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiButton button = new UiButton("ray-loss", new Size2(20, 20));
        button.setBounds(new Bounds2(40, 40, 60, 60));
        AtomicInteger clicks = new AtomicInteger();
        List<UiEventType> events = new ArrayList<>();
        button.setOnClick(clicks::incrementAndGet);
        button.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add(UiEventType.POINTER_CANCEL));
        button.addEventListener(UiEventType.POINTER_UP, false,
            event -> events.add(UiEventType.POINTER_UP));
        root.addChild(button);
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        Ray3 ray = new Ray3(new Vec3(0, 0, 2), new Vec3(0, 0, -1));
        PointerInputQueue queue = new PointerInputQueue();
        queue.enqueue(PointerInputEvent.Type.PRESS, 0, PointerSource.MOUSE,
            Optional.of(ray), PointerButton.PRIMARY);
        queue.enqueue(PointerInputEvent.Type.MOVE, 0, PointerSource.MOUSE,
            Optional.empty(), PointerButton.NONE);
        queue.enqueue(PointerInputEvent.Type.RELEASE, 0, PointerSource.MOUSE,
            Optional.of(ray), PointerButton.PRIMARY);

        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            assertEquals(3, router.processQueuedInput(queue));
        }

        assertEquals(List.of(UiEventType.POINTER_CANCEL), events);
        assertEquals(0, clicks.get());
        runtime.close();
        root.close();
    }


    @Test
    void overflowCancellationQuarantinesPointerUntilAllButtonsAreReleased() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        SpatialNode surface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiButton button = new UiButton("overflow", new Size2(20, 20));
        button.setBounds(new Bounds2(40, 40, 60, 60));
        AtomicInteger downs = new AtomicInteger();
        AtomicInteger cancels = new AtomicInteger();
        AtomicInteger clicks = new AtomicInteger();
        button.setOnClick(clicks::incrementAndGet);
        button.addEventListener(UiEventType.POINTER_DOWN, false, event -> downs.incrementAndGet());
        button.addEventListener(UiEventType.POINTER_CANCEL, false, event -> cancels.incrementAndGet());
        root.addChild(button);
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        Ray3 ray = new Ray3(new Vec3(0, 0, 2), new Vec3(0, 0, -1));
        PointerInputQueue queue = new PointerInputQueue();
        queue.enqueue(PointerInputEvent.Type.PRESS, 0, PointerSource.MOUSE,
            Optional.of(ray), PointerButton.PRIMARY);

        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            assertEquals(1, router.processQueuedInput(queue));
            queue.enqueue(PointerInputEvent.Type.OVERFLOW_CANCEL, 0, PointerSource.MOUSE,
                Optional.empty(), PointerButton.NONE);
            assertEquals(1, router.processQueuedInput(queue));

            // A later ordinary CANCEL must not clear the overflow quarantine.
            queue.enqueue(PointerInputEvent.Type.CANCEL, 0, PointerSource.MOUSE,
                Optional.empty(), PointerButton.NONE);
            assertEquals(1, router.processQueuedInput(queue));

            // Queued movement has no authoritative button snapshot and must not lift quarantine.
            queue.enqueueMove(0, PointerSource.MOUSE, Optional.of(ray));
            assertEquals(1, router.processQueuedInput(queue));

            // A still-held physical button must not immediately recreate the cancelled press.
            router.update(Optional.of(ray), Set.of(PointerButton.PRIMARY));
            assertEquals(1, downs.get());
            assertEquals(1, cancels.get());

            // Once all buttons are released, a fresh interaction can begin.
            router.update(Optional.of(ray), Set.of());
            router.update(Optional.of(ray), Set.of(PointerButton.PRIMARY));
            router.update(Optional.of(ray), Set.of());
        }

        assertEquals(2, downs.get());
        assertEquals(1, cancels.get());
        assertEquals(1, clicks.get());
        runtime.close();
        root.close();
    }


    @Test
    void focusLossQuarantineWaitsForCompleteButtonRelease() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        SpatialNode surface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiButton button = new UiButton("focus-loss", new Size2(20, 20));
        button.setBounds(new Bounds2(40, 40, 60, 60));
        AtomicInteger downs = new AtomicInteger();
        AtomicInteger cancels = new AtomicInteger();
        AtomicInteger clicks = new AtomicInteger();
        button.setOnClick(clicks::incrementAndGet);
        button.addEventListener(UiEventType.POINTER_DOWN, false, event -> downs.incrementAndGet());
        button.addEventListener(UiEventType.POINTER_CANCEL, false, event -> cancels.incrementAndGet());
        root.addChild(button);
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        Ray3 ray = new Ray3(new Vec3(0, 0, 2), new Vec3(0, 0, -1));
        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            router.update(Optional.of(ray), Set.of(PointerButton.PRIMARY, PointerButton.SECONDARY));
            router.quarantine(0);

            // Focus may return while a physical button is still held.
            router.update(Optional.of(ray), Set.of(PointerButton.PRIMARY, PointerButton.SECONDARY));
            assertEquals(2, downs.get());
            assertEquals(2, cancels.get());

            // Releasing only one button is not enough to resume input.
            router.update(Optional.of(ray), Set.of(PointerButton.SECONDARY));
            assertEquals(2, downs.get());
            router.update(Optional.of(ray), Set.of());
            router.update(Optional.of(ray), Set.of(PointerButton.PRIMARY));
            router.update(Optional.of(ray), Set.of());
        }

        assertEquals(3, downs.get());
        assertEquals(2, cancels.get());
        assertEquals(1, clicks.get());
        runtime.close();
        root.close();
    }

    @Test
    void quarantinedPointerCannotScrollAndGlobalCancelResetsInputSession() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        SpatialNode surface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiButton button = new UiButton("session-reset", new Size2(20, 20));
        button.setBounds(new Bounds2(40, 40, 60, 60));
        AtomicInteger clicks = new AtomicInteger();
        button.setOnClick(clicks::incrementAndGet);
        root.addChild(button);
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        Ray3 ray = new Ray3(new Vec3(0, 0, 2), new Vec3(0, 0, -1));
        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            router.quarantine(0);
            assertFalse(router.scroll(Optional.of(ray), 0, 1));

            // A full session reset is different from transient focus quarantine.
            router.cancel();
            router.update(Optional.of(ray), Set.of(PointerButton.PRIMARY));
            router.update(Optional.of(ray), Set.of());
        }

        assertEquals(1, clicks.get());
        runtime.close();
        root.close();
    }

    @Test
    void nearerSurfaceWithoutUiOccludesInteractiveSurfaceInAnotherScene() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance interactive = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        SpatialInstance occluder = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(2, runtime.update(PlacementContext.empty()));

        SpatialNode background = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(new Vec3(0, 0, 0), Quaternion.IDENTITY, Vec3.ONE));
        UiElement root = new UiElement()
            .setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        AtomicInteger clicks = new AtomicInteger();
        UiButton button = new UiButton("background", new Size2(20, 20));
        button.setBounds(new Bounds2(40, 40, 60, 60));
        button.setOnClick(clicks::incrementAndGet);
        root.addChild(button);
        background.setUiRoot(root);
        interactive.scene().root().addChild(background);

        SpatialNode front = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(new Vec3(0, 0, 1), Quaternion.IDENTITY, Vec3.ONE));
        occluder.scene().root().addChild(front);

        Ray3 ray = new Ray3(new Vec3(0, 0, 3), new Vec3(0, 0, -1));
        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            router.update(Optional.of(ray), PointerButton.PRIMARY);
            router.update(Optional.of(ray), PointerButton.NONE);
        }

        assertEquals(0, clicks.get());
        runtime.close();
        root.close();
    }

    @Test
    void routesScrollToTheNearestInteractiveUiSurface() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        SpatialNode surface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        UiElement root = new UiElement()
            .setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiButton button = new UiButton("scroll target", new Size2(20, 20));
        button.setBounds(new Bounds2(40, 40, 60, 60));
        root.addChild(button);
        AtomicInteger scrollEvents = new AtomicInteger();
        root.addEventListener(UiEventType.SCROLL, false, event -> {
            PointerEventData data = (PointerEventData) event.payload();
            assertEquals(0.0, data.scrollX(), 1.0e-9);
            assertEquals(-1.0, data.scrollY(), 1.0e-9);
            scrollEvents.incrementAndGet();
        });
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        Ray3 ray = new Ray3(new Vec3(0, 0, 2), new Vec3(0, 0, -1));
        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            assertTrue(router.scroll(Optional.of(ray), 0, -1));
            assertFalse(router.scroll(Optional.of(ray), 0, 0));
            assertFalse(router.scroll(Optional.empty(), 0, -1));
        }

        assertEquals(1, scrollEvents.get());
        runtime.close();
        root.close();
    }

    @Test
    void tracksSimultaneousHeldButtonsWithoutOverwritingTransitions() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        SpatialNode surface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        UiElement root = new UiElement()
            .setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiButton button = new UiButton("multi-button", new Size2(20, 20));
        button.setBounds(new Bounds2(40, 40, 60, 60));
        AtomicInteger clicks = new AtomicInteger();
        button.setOnClick(clicks::incrementAndGet);
        root.addChild(button);
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        Ray3 ray = new Ray3(new Vec3(0, 0, 2), new Vec3(0, 0, -1));
        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            assertTrue(router.update(Optional.of(ray),
                Set.of(PointerButton.PRIMARY, PointerButton.SECONDARY)));
            assertTrue(router.update(Optional.of(ray), Set.of(PointerButton.SECONDARY)));
            assertEquals(1, clicks.get());
            assertTrue(router.update(Optional.of(ray), Set.of()));
            assertEquals(2, clicks.get());
            assertThrows(IllegalArgumentException.class,
                () -> router.update(Optional.of(ray), Set.of(PointerButton.NONE)));
        }

        runtime.close();
        root.close();
    }

    @Test
    void refreshesLogicalDimensionsWhenUiRootIsResized() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        SpatialNode surface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        UiElement root = new UiElement()
            .setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        AtomicInteger clicks = new AtomicInteger();
        UiButton button = new UiButton("resized", new Size2(20, 20));
        button.setBounds(new Bounds2(140, 40, 160, 60));
        button.setOnClick(clicks::incrementAndGet);
        root.addChild(button);
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        Ray3 ray = new Ray3(new Vec3(0.5, 0.0, 2), new Vec3(0, 0, -1));
        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            router.update(Optional.of(ray), PointerButton.PRIMARY);
            router.update(Optional.of(ray), PointerButton.NONE);
            assertEquals(0, clicks.get());

            root.setBounds(new Bounds2(0, 0, 200, 100));
            router.update(Optional.of(ray), PointerButton.PRIMARY);
            router.update(Optional.of(ray), PointerButton.NONE);
            assertEquals(1, clicks.get());
        }

        runtime.close();
        root.close();
    }

    @Test
    void routesMultipleRuntimePointersIndependently() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        SpatialNode surface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiButton button = new UiButton("shared target", new Size2(20, 20));
        button.setBounds(new Bounds2(40, 40, 60, 60));
        AtomicInteger clicks = new AtomicInteger();
        List<PointerSource> observedSources = new ArrayList<>();
        button.setOnClick(clicks::incrementAndGet);
        for (UiEventType type : List.of(
            UiEventType.POINTER_DOWN, UiEventType.POINTER_UP, UiEventType.CLICK
        )) {
            button.addEventListener(type, false, event ->
                observedSources.add(((PointerEventData) event.payload()).source()));
        }
        root.addChild(button);
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        Ray3 ray = new Ray3(new Vec3(0, 0, 2), new Vec3(0, 0, -1));
        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            assertTrue(router.update(11, Optional.of(ray), Set.of(PointerButton.PRIMARY)));
            assertTrue(router.update(
                12, PointerSource.CONTROLLER, Optional.of(ray), Set.of(PointerButton.SECONDARY)
            ));
            assertThrows(IllegalStateException.class, () -> router.update(
                12, PointerSource.MOUSE, Optional.of(ray), Set.of(PointerButton.SECONDARY)
            ));
            router.update(11, Optional.of(ray), Set.of());
            assertEquals(1, clicks.get());
            router.update(12, PointerSource.CONTROLLER, Optional.of(ray), Set.of());
            assertEquals(2, clicks.get());
            assertTrue(router.cancel(11));
            assertTrue(router.cancel(12));
            assertTrue(router.update(
                12, PointerSource.MOUSE, Optional.of(ray), Set.of()
            ));
            assertTrue(router.cancel(12));
        }
        assertEquals(List.of(
            PointerSource.MOUSE, PointerSource.CONTROLLER,
            PointerSource.MOUSE, PointerSource.MOUSE,
            PointerSource.CONTROLLER, PointerSource.CONTROLLER
        ), observedSources);

        runtime.close();
        root.close();
    }

    @Test
    void surfaceChangeWhileButtonHeldDoesNotLeakReleaseToNewSurface() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance nearInstance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        SpatialInstance farInstance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(2, runtime.update(PlacementContext.empty()));

        UiElement nearRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiButton nearButton = new UiButton("near", new Size2(20, 20));
        nearButton.setBounds(new Bounds2(40, 40, 60, 60));
        nearRoot.addChild(nearButton);
        SpatialNode nearSurface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(new Vec3(0, 0, 1), Quaternion.IDENTITY, Vec3.ONE));
        nearSurface.setUiRoot(nearRoot);
        nearInstance.scene().root().addChild(nearSurface);

        UiElement farRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiButton farButton = new UiButton("far", new Size2(20, 20));
        farButton.setBounds(new Bounds2(40, 40, 60, 60));
        farRoot.addChild(farButton);
        SpatialNode farSurface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(new Vec3(0, 0, 0), Quaternion.IDENTITY, Vec3.ONE));
        farSurface.setUiRoot(farRoot);
        farInstance.scene().root().addChild(farSurface);

        AtomicInteger farUps = new AtomicInteger();
        AtomicInteger farClicks = new AtomicInteger();
        farButton.addEventListener(UiEventType.POINTER_UP, false, event -> farUps.incrementAndGet());
        farButton.addEventListener(UiEventType.CLICK, false, event -> farClicks.incrementAndGet());

        Ray3 ray = new Ray3(new Vec3(0, 0, 3), new Vec3(0, 0, -1));
        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            router.update(Optional.of(ray), PointerButton.PRIMARY);
            nearSurface.setVisible(false);
            router.update(Optional.of(ray), PointerButton.PRIMARY);
            router.update(Optional.of(ray), PointerButton.NONE);
        }

        assertEquals(0, farUps.get());
        assertEquals(0, farClicks.get());
        runtime.close();
        nearRoot.close();
        farRoot.close();
    }

    @Test
    void replacingWorldInstanceDoesNotTransferHeldPointerPressToNewInstance() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance oldInstance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement oldRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement oldTarget = new UiElement().setBounds(new Bounds2(40, 40, 60, 60));
        oldRoot.addChild(oldTarget);
        SpatialNode oldSurface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        oldSurface.setUiRoot(oldRoot);
        oldInstance.scene().root().addChild(oldSurface);

        AtomicInteger oldDowns = new AtomicInteger();
        AtomicInteger oldCancels = new AtomicInteger();
        AtomicInteger newDowns = new AtomicInteger();
        AtomicInteger newUps = new AtomicInteger();
        AtomicInteger newClicks = new AtomicInteger();
        oldTarget.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> oldDowns.incrementAndGet());
        oldTarget.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> oldCancels.incrementAndGet());

        UiElement newRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement newTarget = new UiElement().setBounds(new Bounds2(40, 40, 60, 60));
        newRoot.addChild(newTarget);
        SpatialNode newSurface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        newSurface.setUiRoot(newRoot);

        newTarget.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> newDowns.incrementAndGet());
        newTarget.addEventListener(UiEventType.POINTER_UP, false,
            event -> newUps.incrementAndGet());
        newTarget.addEventListener(UiEventType.CLICK, false,
            event -> newClicks.incrementAndGet());

        Ray3 ray = new Ray3(new Vec3(0, 0, 2), new Vec3(0, 0, -1));
        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            assertTrue(router.update(Optional.of(ray), Set.of(PointerButton.PRIMARY)));
            assertEquals(1, oldDowns.get());

            assertTrue(runtime.removeInstance(oldInstance));
            SpatialInstance newInstance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
            assertEquals(1, runtime.update(PlacementContext.empty()));
            newInstance.scene().root().addChild(newSurface);

            // The old physical press is cancelled with the removed world and
            // must not become a new press in the replacement world.
            assertTrue(router.update(Optional.of(ray), Set.of(PointerButton.PRIMARY)));
            assertEquals(1, oldCancels.get());
            assertEquals(0, newDowns.get());

            // Its eventual release is also stale and cannot complete a click.
            assertTrue(router.update(Optional.of(ray), Set.of()));
            assertEquals(0, newUps.get());
            assertEquals(0, newClicks.get());

            // Only a fresh press after the release may interact with the new world.
            assertTrue(router.update(Optional.of(ray), Set.of(PointerButton.PRIMARY)));
            assertTrue(router.update(Optional.of(ray), Set.of()));
        }

        assertEquals(1, oldDowns.get());
        assertEquals(1, oldCancels.get());
        assertEquals(1, newDowns.get());
        assertEquals(1, newUps.get());
        assertEquals(1, newClicks.get());
        runtime.close();
        oldRoot.close();
        newRoot.close();
    }

    @Test
    void removedInstancesAreDroppedFromInputRouting() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            router.update(Optional.of(new Ray3(Vec3.ZERO, new Vec3(0, 0, -1))), PointerButton.NONE);
            assertTrue(runtime.removeInstance(instance));
            assertDoesNotThrow(() ->
                router.update(Optional.empty(), PointerButton.NONE)
            );
        }
        runtime.close();
    }

    @Test
    void replacingUiRootCancelsEveryHeldButtonAndDoesNotLeakIntoReplacement() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        SpatialNode surface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        UiElement originalRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement originalTarget = new UiElement().setBounds(new Bounds2(40, 40, 60, 60));
        UiElement replacementRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement replacementTarget = new UiElement().setBounds(new Bounds2(40, 40, 60, 60));
        originalRoot.addChild(originalTarget);
        replacementRoot.addChild(replacementTarget);
        surface.setUiRoot(originalRoot);
        instance.scene().root().addChild(surface);

        AtomicInteger originalDowns = new AtomicInteger();
        AtomicInteger originalCancels = new AtomicInteger();
        AtomicInteger originalUps = new AtomicInteger();
        AtomicInteger originalClicks = new AtomicInteger();
        AtomicInteger replacementDowns = new AtomicInteger();
        AtomicInteger replacementUps = new AtomicInteger();
        AtomicInteger replacementClicks = new AtomicInteger();
        originalTarget.addEventListener(UiEventType.POINTER_DOWN, false, event -> {
            originalDowns.incrementAndGet();
            // Defer registration replacement until the next runtime update;
            // both simultaneous button transitions still belong to this root.
            surface.setUiRoot(replacementRoot);
        });
        originalTarget.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> originalCancels.incrementAndGet());
        originalTarget.addEventListener(UiEventType.POINTER_UP, false,
            event -> originalUps.incrementAndGet());
        originalTarget.addEventListener(UiEventType.CLICK, false,
            event -> originalClicks.incrementAndGet());
        replacementTarget.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> replacementDowns.incrementAndGet());
        replacementTarget.addEventListener(UiEventType.POINTER_UP, false,
            event -> replacementUps.incrementAndGet());
        replacementTarget.addEventListener(UiEventType.CLICK, false,
            event -> replacementClicks.incrementAndGet());

        Ray3 ray = new Ray3(new Vec3(0, 0, 2), new Vec3(0, 0, -1));
        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            assertTrue(router.update(Optional.of(ray),
                Set.of(PointerButton.PRIMARY, PointerButton.SECONDARY)));
            assertEquals(2, originalDowns.get());

            // Synchronization observes the changed UI root and cancels both
            // button-specific press lifecycles on the old tree.
            assertTrue(router.update(Optional.of(ray),
                Set.of(PointerButton.PRIMARY, PointerButton.SECONDARY)));
            assertEquals(2, originalCancels.get());
            assertEquals(0, replacementDowns.get());

            // Releasing the old physical buttons cannot target the new tree.
            assertTrue(router.update(Optional.of(ray), Set.of()));
            assertEquals(0, originalUps.get());
            assertEquals(0, originalClicks.get());
            assertEquals(0, replacementUps.get());
            assertEquals(0, replacementClicks.get());

            // A genuinely new interaction on the replacement root works.
            assertTrue(router.update(Optional.of(ray), Set.of(PointerButton.PRIMARY)));
            assertTrue(router.update(Optional.of(ray), Set.of()));
        }

        assertEquals(2, originalDowns.get());
        assertEquals(2, originalCancels.get());
        assertEquals(0, originalUps.get());
        assertEquals(0, originalClicks.get());
        assertEquals(1, replacementDowns.get());
        assertEquals(1, replacementUps.get());
        assertEquals(1, replacementClicks.get());
        runtime.close();
        originalRoot.close();
        replacementRoot.close();
    }


    @Test
    void disposingUiRootWhileMultiplePointersArePressedDoesNotLeakIntoRecreatedRoot() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        SpatialNode surface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        UiElement originalRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement originalTarget = new UiElement().setBounds(new Bounds2(40, 40, 60, 60));
        originalRoot.addChild(originalTarget);
        surface.setUiRoot(originalRoot);
        instance.scene().root().addChild(surface);

        AtomicInteger originalDowns = new AtomicInteger();
        AtomicInteger replacementDowns = new AtomicInteger();
        AtomicInteger replacementUps = new AtomicInteger();
        AtomicInteger replacementClicks = new AtomicInteger();
        originalTarget.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> originalDowns.incrementAndGet());

        UiElement replacementRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement replacementTarget = new UiElement().setBounds(new Bounds2(40, 40, 60, 60));
        replacementRoot.addChild(replacementTarget);
        replacementTarget.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> replacementDowns.incrementAndGet());
        replacementTarget.addEventListener(UiEventType.POINTER_UP, false,
            event -> replacementUps.incrementAndGet());
        replacementTarget.addEventListener(UiEventType.CLICK, false,
            event -> replacementClicks.incrementAndGet());

        Ray3 ray = new Ray3(new Vec3(0, 0, 2), new Vec3(0, 0, -1));
        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            assertTrue(router.update(31, Optional.of(ray), Set.of(PointerButton.PRIMARY)));
            assertTrue(router.update(32, Optional.of(ray), Set.of(PointerButton.SECONDARY)));
            assertEquals(2, originalDowns.get());

            // Disposal makes the old target ineligible for callbacks. The next
            // synchronization must still discard both in-flight pointer states.
            originalRoot.close();
            surface.clearUiRoot();
            assertFalse(router.update(31, Optional.of(ray), Set.of(PointerButton.PRIMARY)));
            assertFalse(router.update(32, Optional.of(ray), Set.of(PointerButton.SECONDARY)));

            surface.setUiRoot(replacementRoot);
            assertTrue(router.update(31, Optional.of(ray), Set.of(PointerButton.PRIMARY)));
            assertTrue(router.update(32, Optional.of(ray), Set.of(PointerButton.SECONDARY)));
            assertEquals(0, replacementDowns.get());

            // Releases belonging to the old physical presses cannot complete
            // against the newly registered root.
            router.update(31, Optional.of(ray), Set.of());
            router.update(32, Optional.of(ray), Set.of());
            assertEquals(0, replacementUps.get());
            assertEquals(0, replacementClicks.get());

            // Fresh presses after both releases are routed normally.
            router.update(31, Optional.of(ray), Set.of(PointerButton.PRIMARY));
            router.update(31, Optional.of(ray), Set.of());
        }

        assertEquals(2, originalDowns.get());
        assertEquals(1, replacementDowns.get());
        assertEquals(1, replacementUps.get());
        assertEquals(1, replacementClicks.get());
        runtime.close();
        replacementRoot.close();
    }

    @Test
    void removingSurfaceFromSceneCancelsEveryActivePointerSequence() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        SpatialNode surface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(40, 40, 60, 60));
        root.addChild(target);
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        AtomicInteger downs = new AtomicInteger();
        AtomicInteger cancels = new AtomicInteger();
        AtomicInteger ups = new AtomicInteger();
        AtomicInteger clicks = new AtomicInteger();
        target.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> downs.incrementAndGet());
        target.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> cancels.incrementAndGet());
        target.addEventListener(UiEventType.POINTER_UP, false,
            event -> ups.incrementAndGet());
        target.addEventListener(UiEventType.CLICK, false,
            event -> clicks.incrementAndGet());

        Ray3 ray = new Ray3(new Vec3(0, 0, 2), new Vec3(0, 0, -1));
        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            router.update(41, Optional.of(ray), Set.of(PointerButton.PRIMARY));
            router.update(42, Optional.of(ray), Set.of(PointerButton.SECONDARY));
            assertEquals(2, downs.get());

            assertTrue(instance.scene().root().removeChild(surface));
            router.update(41, Optional.of(ray), Set.of(PointerButton.PRIMARY));
            router.update(42, Optional.of(ray), Set.of(PointerButton.SECONDARY));
            assertEquals(2, cancels.get());

            // A release after removal cannot be delivered to the detached tree.
            router.update(41, Optional.of(ray), Set.of());
            router.update(42, Optional.of(ray), Set.of());
        }

        assertEquals(2, downs.get());
        assertEquals(2, cancels.get());
        assertEquals(0, ups.get());
        assertEquals(0, clicks.get());
        runtime.close();
        root.close();
        surface.dispose();
    }


    @Test
    void unregisteringOneSurfacePreservesSharedUiRootOnAnotherSurface() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement sharedRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(40, 40, 60, 60));
        sharedRoot.addChild(target);

        SpatialNode nearSurface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(new Vec3(0, 0, 1), Quaternion.IDENTITY, Vec3.ONE))
            .setUiRoot(sharedRoot);
        SpatialNode farSurface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(new Vec3(0, 0, 0), Quaternion.IDENTITY, Vec3.ONE))
            .setUiRoot(sharedRoot);
        instance.scene().root().addChild(nearSurface).addChild(farSurface);

        AtomicInteger downs = new AtomicInteger();
        AtomicInteger cancels = new AtomicInteger();
        AtomicInteger ups = new AtomicInteger();
        AtomicInteger clicks = new AtomicInteger();
        target.addEventListener(UiEventType.POINTER_DOWN, false, event -> downs.incrementAndGet());
        target.addEventListener(UiEventType.POINTER_CANCEL, false, event -> cancels.incrementAndGet());
        target.addEventListener(UiEventType.POINTER_UP, false, event -> ups.incrementAndGet());
        target.addEventListener(UiEventType.CLICK, false, event -> clicks.incrementAndGet());

        Ray3 ray = new Ray3(new Vec3(0, 0, 3), new Vec3(0, 0, -1));
        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            assertTrue(router.update(Optional.of(ray), PointerButton.PRIMARY));
            assertEquals(1, downs.get());

            // Removing the nearer registration cancels its active sequence.
            // The same retained UI root remains registered by the far surface.
            assertTrue(instance.scene().root().removeChild(nearSurface));
            assertTrue(router.update(Optional.of(ray), PointerButton.PRIMARY));
            assertEquals(1, cancels.get());
            assertEquals(1, downs.get());

            // The old physical release cannot complete the cancelled press.
            router.update(Optional.of(ray), PointerButton.NONE);
            assertEquals(0, ups.get());
            assertEquals(0, clicks.get());

            // A fresh press is routed through the still-registered far surface.
            router.update(Optional.of(ray), PointerButton.PRIMARY);
            router.update(Optional.of(ray), PointerButton.NONE);
        }

        assertEquals(2, downs.get());
        assertEquals(1, cancels.get());
        assertEquals(1, ups.get());
        assertEquals(1, clicks.get());
        runtime.close();
        sharedRoot.close();
        nearSurface.dispose();
    }



    @Test
    void clearingOneSharedRootSurfaceCancelsOnlyItsPointerStream() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement sharedRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(40, 40, 60, 60));
        sharedRoot.addChild(target);

        SpatialNode nearSurface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(new Vec3(0, 0, 1), Quaternion.IDENTITY, Vec3.ONE))
            .setUiRoot(sharedRoot);
        SpatialNode farSurface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(new Vec3(3, 0, 1), Quaternion.IDENTITY, Vec3.ONE))
            .setUiRoot(sharedRoot);
        instance.scene().root().addChild(nearSurface).addChild(farSurface);

        AtomicInteger downs = new AtomicInteger();
        AtomicInteger cancels = new AtomicInteger();
        AtomicInteger ups = new AtomicInteger();
        AtomicInteger clicks = new AtomicInteger();
        target.addEventListener(UiEventType.POINTER_DOWN, false, event -> downs.incrementAndGet());
        target.addEventListener(UiEventType.POINTER_CANCEL, false, event -> cancels.incrementAndGet());
        target.addEventListener(UiEventType.POINTER_UP, false, event -> ups.incrementAndGet());
        target.addEventListener(UiEventType.CLICK, false, event -> clicks.incrementAndGet());

        Ray3 nearRay = new Ray3(new Vec3(0, 0, 3), new Vec3(0, 0, -1));
        Ray3 farRay = new Ray3(new Vec3(3, 0, 3), new Vec3(0, 0, -1));
        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            assertTrue(router.update(601, Optional.of(nearRay), Set.of(PointerButton.PRIMARY)));
            assertTrue(router.update(602, Optional.of(farRay), Set.of(PointerButton.PRIMARY)));
            assertEquals(2, downs.get());

            nearSurface.clearUiRoot();
            assertFalse(router.update(601, Optional.of(nearRay), Set.of(PointerButton.PRIMARY)),
                "the now-unregistered nearer surface remains an occluder");
            assertTrue(router.update(602, Optional.of(farRay), Set.of(PointerButton.PRIMARY)),
                "the other surface continues routing its independent pointer");
            assertEquals(1, cancels.get());
            assertEquals(2, downs.get());

            router.update(601, Optional.of(nearRay), Set.of());
            assertTrue(router.update(602, Optional.of(farRay), Set.of()));
            assertEquals(1, ups.get());
            assertEquals(1, clicks.get());
        }

        assertEquals(1, cancels.get());
        runtime.close();
        sharedRoot.close();
        nearSurface.dispose();
        farSurface.dispose();
    }


    @Test
    void reparentingSurfaceCancelsActivePointerBeforeNewTransformTakesEffect() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        SpatialNode firstParent = new SpatialNode()
            .setLocalTransform(new Transform3(new Vec3(0, 0, 0), Quaternion.IDENTITY, Vec3.ONE));
        SpatialNode secondParent = new SpatialNode()
            .setLocalTransform(new Transform3(new Vec3(0, 0, 0.5), Quaternion.IDENTITY, Vec3.ONE));
        SpatialNode surface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(new Vec3(0, 0, 1), Quaternion.IDENTITY, Vec3.ONE));
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(40, 40, 60, 60));
        root.addChild(target);
        surface.setUiRoot(root);
        firstParent.addChild(surface);
        instance.scene().root().addChild(firstParent).addChild(secondParent);

        AtomicInteger downs = new AtomicInteger();
        AtomicInteger cancels = new AtomicInteger();
        AtomicInteger ups = new AtomicInteger();
        AtomicInteger clicks = new AtomicInteger();
        target.addEventListener(UiEventType.POINTER_DOWN, false, event -> downs.incrementAndGet());
        target.addEventListener(UiEventType.POINTER_CANCEL, false, event -> cancels.incrementAndGet());
        target.addEventListener(UiEventType.POINTER_UP, false, event -> ups.incrementAndGet());
        target.addEventListener(UiEventType.CLICK, false, event -> clicks.incrementAndGet());

        Ray3 ray = new Ray3(new Vec3(0, 0, 3), new Vec3(0, 0, -1));
        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            assertTrue(router.update(Optional.of(ray), PointerButton.PRIMARY));
            assertEquals(1, downs.get());

            // addChild reparents the surface. The changed ancestry and world
            // transform invalidate the previous coordinate-space registration.
            secondParent.addChild(surface);
            assertTrue(router.update(Optional.of(ray), PointerButton.PRIMARY));
            assertEquals(1, cancels.get());
            assertEquals(1, downs.get());

            // The original physical release cannot complete against the
            // reparented surface's new coordinate space.
            router.update(Optional.of(ray), PointerButton.NONE);
            assertEquals(0, ups.get());
            assertEquals(0, clicks.get());

            // A new press against the reparented surface works normally.
            router.update(Optional.of(ray), PointerButton.PRIMARY);
            router.update(Optional.of(ray), PointerButton.NONE);
        }

        assertEquals(2, downs.get());
        assertEquals(1, cancels.get());
        assertEquals(1, ups.get());
        assertEquals(1, clicks.get());
        runtime.close();
        root.close();
        firstParent.dispose();
        secondParent.dispose();
    }

    @Test
    void reparentingAncestorInvalidatesDescendantSurfaceRegistration() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        SpatialNode firstParent = new SpatialNode();
        SpatialNode secondParent = new SpatialNode()
            .setLocalTransform(new Transform3(new Vec3(0, 0, 0.25), Quaternion.IDENTITY, Vec3.ONE));
        SpatialNode intermediate = new SpatialNode();
        SpatialNode surface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(40, 40, 60, 60));
        root.addChild(target);
        surface.setUiRoot(root);
        intermediate.addChild(surface);
        firstParent.addChild(intermediate);
        instance.scene().root().addChild(firstParent).addChild(secondParent);

        AtomicInteger downs = new AtomicInteger();
        AtomicInteger cancels = new AtomicInteger();
        target.addEventListener(UiEventType.POINTER_DOWN, false, event -> downs.incrementAndGet());
        target.addEventListener(UiEventType.POINTER_CANCEL, false, event -> cancels.incrementAndGet());

        Ray3 ray = new Ray3(new Vec3(0, 0, 2), new Vec3(0, 0, -1));
        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            assertTrue(router.update(Optional.of(ray), PointerButton.PRIMARY));
            assertEquals(1, downs.get());

            secondParent.addChild(intermediate);
            router.update(Optional.of(ray), PointerButton.PRIMARY);
            assertEquals(1, cancels.get());
            assertEquals(1, downs.get());
        }

        runtime.close();
        root.close();
        firstParent.dispose();
        secondParent.dispose();
    }


    @Test
    void movingSurfaceWithoutReparentingPreservesActivePointerCapture() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        SpatialNode surface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(new Vec3(0, 0, 1), Quaternion.IDENTITY, Vec3.ONE));
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(40, 40, 60, 60));
        root.addChild(target);
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        AtomicInteger downs = new AtomicInteger();
        AtomicInteger cancels = new AtomicInteger();
        AtomicInteger ups = new AtomicInteger();
        AtomicInteger clicks = new AtomicInteger();
        target.addEventListener(UiEventType.POINTER_DOWN, false, event -> downs.incrementAndGet());
        target.addEventListener(UiEventType.POINTER_CANCEL, false, event -> cancels.incrementAndGet());
        target.addEventListener(UiEventType.POINTER_UP, false, event -> ups.incrementAndGet());
        target.addEventListener(UiEventType.CLICK, false, event -> clicks.incrementAndGet());

        Ray3 ray = new Ray3(new Vec3(0, 0, 3), new Vec3(0, 0, -1));
        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            assertTrue(router.update(Optional.of(ray), PointerButton.PRIMARY));
            assertEquals(1, downs.get());

            // Animation or tracking updates may move a surface every frame.
            // This changes the hit transform, not the surface's UI registration.
            surface.setLocalTransform(new Transform3(
                new Vec3(0, 0, 1.25), Quaternion.IDENTITY, Vec3.ONE
            ));
            assertTrue(router.update(Optional.of(ray), PointerButton.PRIMARY));
            assertEquals(0, cancels.get());
            assertEquals(1, downs.get());

            router.update(Optional.of(ray), PointerButton.NONE);
            assertEquals(1, ups.get());
            assertEquals(1, clicks.get());
        }

        runtime.close();
        root.close();
        surface.dispose();
    }



    @Test
    void cancelAllPointersContinuesAfterListenerFailureAndDetachesRuntimeState() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        root.addChild(target);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);
        Ray3 ray = new Ray3(new Vec3(0, 0, 2), new Vec3(0, 0, -1));
        List<String> events = new ArrayList<>();

        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            target.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
                int pointerId = ((PointerEventData) event.payload()).pointerId();
                events.add("cancel:" + pointerId);
                if (pointerId == 90) throw new IllegalStateException("runtime cancel failure");
            });
            target.addEventListener(UiEventType.POINTER_EXIT, false, event -> {
                int pointerId = ((PointerEventData) event.payload()).pointerId();
                events.add("exit:" + pointerId);
            });

            assertTrue(router.update(90, Optional.of(ray), Set.of(PointerButton.PRIMARY)));
            assertTrue(router.update(91, Optional.of(ray), Set.of(PointerButton.PRIMARY)));

            IllegalStateException failure = assertThrows(
                IllegalStateException.class, router::cancel);
            assertEquals("runtime cancel failure", failure.getMessage());
            assertEquals(2, events.stream().filter(value -> value.startsWith("cancel:")).count());
            assertEquals(2, events.stream().filter(value -> value.startsWith("exit:")).count());
            assertDoesNotThrow(() -> router.cancel());
        }

        runtime.close();
        root.close();
    }

    @Test
    void runtimeRouterCloseRemainsClosedWhenPointerCancellationThrows() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        root.addChild(target);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);
        Ray3 ray = new Ray3(new Vec3(0, 0, 2), new Vec3(0, 0, -1));
        SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime);
        target.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> { throw new IllegalArgumentException("runtime close failure"); });

        assertTrue(router.update(Optional.of(ray), Set.of(PointerButton.PRIMARY)));
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class, router::close);
        assertEquals("runtime close failure", failure.getMessage());
        assertDoesNotThrow(router::close);
        assertThrows(IllegalStateException.class,
            () -> router.update(Optional.of(ray), Set.of()));
        runtime.close();
        root.close();
    }

    @Test
    void reentrantRegistrationRefreshSupersedesOuterRemovalSnapshot() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement button = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        root.addChild(button);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        Ray3 ray = new Ray3(new Vec3(0, 0, 2), new Vec3(0, 0, -1));
        AtomicInteger nestedMoves = new AtomicInteger();
        SpatialRuntimeInputRouter[] holder = new SpatialRuntimeInputRouter[1];
        button.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> nestedMoves.incrementAndGet());
        button.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            surface.setVisible(true);
            assertTrue(holder[0].update(56, Optional.of(ray), Set.of(PointerButton.PRIMARY)));
        });

        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            holder[0] = router;
            assertTrue(router.update(56, Optional.of(ray), Set.of(PointerButton.PRIMARY)));
            surface.setVisible(false);
            assertFalse(router.update(56, Optional.of(ray), Set.of(PointerButton.PRIMARY)));
            assertTrue(nestedMoves.get() > 0);
            assertTrue(router.update(56, Optional.of(ray), Set.of(PointerButton.PRIMARY)));
            assertTrue(nestedMoves.get() > 1);
        }

        runtime.close();
        root.close();
    }

    @Test
    void nestedUpdateDuringPointerMoveSupersedesOuterButtonSample() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        root.addChild(target);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        Ray3 ray = new Ray3(new Vec3(0, 0, 2), new Vec3(0, 0, -1));
        AtomicInteger downs = new AtomicInteger();
        SpatialRuntimeInputRouter[] holder = new SpatialRuntimeInputRouter[1];
        target.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> downs.incrementAndGet());
        target.addEventListener(UiEventType.POINTER_MOVE, false, event -> {
            if (holder[0] != null) {
                SpatialRuntimeInputRouter router = holder[0];
                holder[0] = null;
                router.update(71, Optional.empty(), Set.of());
            }
        });

        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            holder[0] = router;
            assertFalse(router.update(71, Optional.of(ray), Set.of(PointerButton.PRIMARY)));
            assertEquals(0, downs.get());
        }

        runtime.close();
        root.close();
    }

    @Test
    void nestedUpdateDuringPointerDownSupersedesOuterHeldButtonSnapshot() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        root.addChild(target);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        Ray3 ray = new Ray3(new Vec3(0, 0, 2), new Vec3(0, 0, -1));
        AtomicInteger cancels = new AtomicInteger();
        SpatialRuntimeInputRouter[] holder = new SpatialRuntimeInputRouter[1];
        target.addEventListener(UiEventType.POINTER_DOWN, false, event -> {
            SpatialRuntimeInputRouter router = holder[0];
            holder[0] = null;
            router.update(72, Optional.empty(), Set.of());
        });
        target.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> cancels.incrementAndGet());

        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            holder[0] = router;
            assertFalse(router.update(72, Optional.of(ray), Set.of(PointerButton.PRIMARY)));
            assertEquals(1, cancels.get());
            assertFalse(router.update(72, Optional.empty(), Set.of()));
        }

        runtime.close();
        root.close();
    }

    @Test
    void nestedUpdateDuringInstanceRemovalSupersedesOuterSynchronization() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance retiring = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        SpatialInstance remaining = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(2, runtime.update(PlacementContext.empty()));

        UiElement retiringRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement retiringTarget = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        retiringRoot.addChild(retiringTarget);
        SpatialNode retiringSurface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        retiringSurface.setUiRoot(retiringRoot);
        retiring.scene().root().addChild(retiringSurface);

        UiElement remainingRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement remainingTarget = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        remainingRoot.addChild(remainingTarget);
        SpatialNode remainingSurface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        remainingSurface.setUiRoot(remainingRoot);
        remaining.scene().root().addChild(remainingSurface);

        Ray3 ray = new Ray3(new Vec3(0, 0, 2), new Vec3(0, 0, -1));
        AtomicInteger nestedMoves = new AtomicInteger();
        SpatialRuntimeInputRouter[] holder = new SpatialRuntimeInputRouter[1];
        remainingTarget.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> nestedMoves.incrementAndGet());
        retiringTarget.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            assertTrue(holder[0].update(91, Optional.of(ray), Set.of()));
        });

        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            holder[0] = router;
            assertTrue(router.update(90, Optional.of(ray), Set.of(PointerButton.PRIMARY)));
            assertTrue(runtime.removeInstance(retiring));
            assertFalse(router.update(90, Optional.of(ray), Set.of(PointerButton.PRIMARY)));
            assertTrue(router.update(91, Optional.of(ray), Set.of()));
            assertTrue(nestedMoves.get() > 0);
        }

        runtime.close();
        retiringRoot.close();
        remainingRoot.close();
    }


    @Test
    void pointersOnDifferentInstancesRemainIndependentWhenOneInstanceIsRemoved() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance leftInstance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        SpatialInstance rightInstance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(2, runtime.update(PlacementContext.empty()));

        UiElement leftRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement leftTarget = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        leftRoot.addChild(leftTarget);
        SpatialNode leftSurface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(new Vec3(-2, 0, 0), Quaternion.IDENTITY, Vec3.ONE));
        leftSurface.setUiRoot(leftRoot);
        leftInstance.scene().root().addChild(leftSurface);

        UiElement rightRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement rightTarget = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        rightRoot.addChild(rightTarget);
        SpatialNode rightSurface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(new Vec3(2, 0, 0), Quaternion.IDENTITY, Vec3.ONE));
        rightSurface.setUiRoot(rightRoot);
        rightInstance.scene().root().addChild(rightSurface);

        Ray3 leftRay = new Ray3(new Vec3(-2, 0, 2), new Vec3(0, 0, -1));
        Ray3 rightRay = new Ray3(new Vec3(2, 0, 2), new Vec3(0, 0, -1));
        AtomicInteger leftCancels = new AtomicInteger();
        AtomicInteger rightCancels = new AtomicInteger();
        AtomicInteger rightMoves = new AtomicInteger();
        leftTarget.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> leftCancels.incrementAndGet());
        rightTarget.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> rightCancels.incrementAndGet());
        rightTarget.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> rightMoves.incrementAndGet());

        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            assertTrue(router.update(801, Optional.of(leftRay), Set.of(PointerButton.PRIMARY)));
            assertTrue(router.update(802, Optional.of(rightRay), Set.of(PointerButton.SECONDARY)));
            assertTrue(runtime.removeInstance(leftInstance));

            int movesBefore = rightMoves.get();
            assertTrue(router.update(802, Optional.of(rightRay), Set.of(PointerButton.SECONDARY)));
            assertEquals(1, leftCancels.get(), "the next runtime synchronization cancels only the removed instance's pointer");
            assertEquals(0, rightCancels.get(), "the surviving instance keeps its pointer sequence");
            assertTrue(rightMoves.get() > movesBefore,
                "the pointer on the surviving instance continues receiving movement");
            assertTrue(router.update(802, Optional.of(rightRay), Set.of()));
            assertEquals(0, rightCancels.get(),
                "releasing the surviving pointer must not be converted into cancellation");
        }

        runtime.close();
        leftRoot.close();
        rightRoot.close();
    }

    @Test
    void reentrantInstanceRemovalStillClosesRetiredRouterAndCancelsRemainingPointers() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance retiring = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        SpatialInstance remaining = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(2, runtime.update(PlacementContext.empty()));

        UiElement retiringRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement retiringTarget = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        retiringRoot.addChild(retiringTarget);
        SpatialNode retiringSurface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(new Vec3(0, 0, 1), Quaternion.IDENTITY, Vec3.ONE));
        retiringSurface.setUiRoot(retiringRoot);
        retiring.scene().root().addChild(retiringSurface);

        UiElement remainingRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement remainingTarget = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        remainingRoot.addChild(remainingTarget);
        SpatialNode remainingSurface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        remainingSurface.setUiRoot(remainingRoot);
        remaining.scene().root().addChild(remainingSurface);

        Ray3 ray = new Ray3(new Vec3(0, 0, 2), new Vec3(0, 0, -1));
        List<Integer> cancelled = new ArrayList<>();
        AtomicInteger remainingMoves = new AtomicInteger();
        SpatialRuntimeInputRouter[] holder = new SpatialRuntimeInputRouter[1];
        retiringTarget.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            int id = ((PointerEventData) event.payload()).pointerId();
            cancelled.add(id);
            if (id == 701) {
                assertTrue(holder[0].update(702, Optional.of(ray), Set.of()));
                throw new IllegalStateException("retiring instance cancellation failed");
            }
        });
        remainingTarget.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> remainingMoves.incrementAndGet());

        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            holder[0] = router;
            assertTrue(router.update(701, Optional.of(ray), Set.of(PointerButton.PRIMARY)));
            assertTrue(router.update(703, Optional.of(ray), Set.of(PointerButton.SECONDARY)));
            assertTrue(runtime.removeInstance(retiring));

            IllegalStateException failure = assertThrows(
                IllegalStateException.class,
                () -> router.update(701, Optional.of(ray), Set.of(PointerButton.PRIMARY))
            );
            assertEquals("retiring instance cancellation failed", failure.getMessage());
            assertEquals(Set.of(701, 703), Set.copyOf(cancelled),
                "closing a superseded retired state must cancel every remaining pointer");
            assertEquals(2, cancelled.size(), "each pointer on the retired instance is cancelled once");
            assertTrue(router.update(702, Optional.of(ray), Set.of()));
            assertTrue(remainingMoves.get() > 0,
                "the nested update on the surviving instance must remain operational");
        }

        runtime.close();
        retiringRoot.close();
        remainingRoot.close();
    }

    @Test
    void replacingSharedSurfaceRootCancelsAllOldPointersAndPreservesReentrantReplacementInput() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement oldRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement oldTarget = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        oldRoot.addChild(oldTarget);
        UiElement replacementRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement replacementTarget = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        replacementRoot.addChild(replacementTarget);

        SpatialNode surface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(oldRoot);
        instance.scene().root().addChild(surface);
        Ray3 ray = new Ray3(new Vec3(0, 0, 2), new Vec3(0, 0, -1));

        List<String> events = new ArrayList<>();
        SpatialRuntimeInputRouter[] holder = new SpatialRuntimeInputRouter[1];
        boolean[] replacedReentrantly = { false };
        oldTarget.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            int id = ((PointerEventData) event.payload()).pointerId();
            events.add("old-cancel:" + id);
            if (id == 501 && !replacedReentrantly[0]) {
                replacedReentrantly[0] = true;
                // The outer refresh has retired the old registration. Reset
                // the physical button snapshot, then establish a new sequence
                // against the replacement root from inside cancellation.
                assertFalse(holder[0].update(501, Optional.empty(), Set.of()));
                assertTrue(holder[0].update(
                    501, Optional.of(ray), Set.of(PointerButton.PRIMARY)
                ));
            }
        });
        replacementTarget.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("replacement-down:" + ((PointerEventData) event.payload()).pointerId()));
        replacementTarget.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> events.add("replacement-move:" + ((PointerEventData) event.payload()).pointerId()));

        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            holder[0] = router;
            assertTrue(router.update(501, Optional.of(ray), Set.of(PointerButton.PRIMARY)));
            assertTrue(router.update(502, Optional.of(ray), Set.of(PointerButton.PRIMARY)));

            surface.setUiRoot(replacementRoot);
            assertFalse(router.update(501, Optional.of(ray), Set.of(PointerButton.PRIMARY)));
            assertTrue(replacedReentrantly[0]);
            assertTrue(events.contains("old-cancel:501"));
            assertTrue(events.contains("old-cancel:502"),
                "the second pointer on the retired registration must also be cancelled");
            assertTrue(events.contains("replacement-down:501"),
                "the nested replacement sequence must survive the outer unregister");
            assertFalse(events.contains("replacement-down:502"));

            assertTrue(router.update(501, Optional.of(ray), Set.of(PointerButton.PRIMARY)));
            assertTrue(events.contains("replacement-move:501"));
            assertTrue(router.update(502, Optional.of(ray), Set.of(PointerButton.PRIMARY)),
                "the replacement surface is still under the pointer");
            assertFalse(events.contains("replacement-down:502"),
                "the cancelled second pointer must not synthesize a press from its old held-button state");
        }

        runtime.close();
        oldRoot.close();
        replacementRoot.close();
    }


    @Test
    void surfaceUnregistrationCancelsEveryPointerEvenWhenOneCancellationListenerThrows() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        root.addChild(target);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);
        Ray3 ray = new Ray3(new Vec3(0, 0, 2), new Vec3(0, 0, -1));
        List<Integer> cancelled = new ArrayList<>();
        target.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            int id = ((PointerEventData) event.payload()).pointerId();
            cancelled.add(id);
            if (id == 601) throw new IllegalStateException("first surface cancellation failed");
        });

        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            assertTrue(router.update(601, Optional.of(ray), Set.of(PointerButton.PRIMARY)));
            assertTrue(router.update(602, Optional.of(ray), Set.of(PointerButton.PRIMARY)));

            instance.scene().root().removeChild(surface);
            IllegalStateException failure = assertThrows(
                IllegalStateException.class,
                () -> router.update(601, Optional.of(ray), Set.of(PointerButton.PRIMARY))
            );
            assertEquals("first surface cancellation failed", failure.getMessage());
            assertEquals(Set.of(601, 602), Set.copyOf(cancelled),
                "a listener failure must not strand later pointer streams on the old root");
            assertEquals(2, cancelled.size(), "each old pointer must be cancelled exactly once");
            assertFalse(router.update(601, Optional.empty(), Set.of()));
            assertFalse(router.update(602, Optional.empty(), Set.of()));
        }

        runtime.close();
        root.close();
    }

    @Test
    void reentrantReplacementInstanceDoesNotInheritRetiredPointerCaptureOrHeldPress() {
        SpatialRuntime runtime = new SpatialRuntime();
        SpatialInstance retiring = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement retiringRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement retiringTarget = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        retiringRoot.addChild(retiringTarget);
        SpatialNode retiringSurface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(new Vec3(0, 0, 1), Quaternion.IDENTITY, Vec3.ONE));
        retiringSurface.setUiRoot(retiringRoot);
        retiring.scene().root().addChild(retiringSurface);

        UiElement replacementRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement replacementTarget = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        replacementRoot.addChild(replacementTarget);
        SpatialNode replacementSurface = new SpatialNode().setSurfaceBounds(new Bounds2(-1, -1, 1, 1));
        replacementSurface.setUiRoot(replacementRoot);

        Ray3 ray = new Ray3(new Vec3(0, 0, 2), new Vec3(0, 0, -1));
        AtomicInteger replacementDowns = new AtomicInteger();
        AtomicInteger replacementMoves = new AtomicInteger();
        AtomicInteger retiredMoves = new AtomicInteger();
        SpatialRuntimeInputRouter[] holder = new SpatialRuntimeInputRouter[1];
        retiringTarget.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> retiredMoves.incrementAndGet());
        replacementTarget.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> replacementDowns.incrementAndGet());
        replacementTarget.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> replacementMoves.incrementAndGet());
        retiringTarget.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            SpatialInstance replacement =
                runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
            replacement.scene().root().addChild(replacementSurface);
            assertEquals(1, runtime.update(PlacementContext.empty()));
            // The same logical pointer ID and still-held button are presented
            // reentrantly. The old press is cancelled, not replayed on the new scene.
            assertTrue(holder[0].update(901, Optional.of(ray), Set.of(PointerButton.PRIMARY)));
        });

        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            holder[0] = router;
            assertTrue(router.update(901, Optional.of(ray), Set.of(PointerButton.PRIMARY)));
            assertTrue(router.capturePointer(901, retiringTarget),
                "the retiring pointer begins with capture in its old instance");

            int retiredMovesBeforeRemoval = retiredMoves.get();

            assertTrue(runtime.removeInstance(retiring));
            assertFalse(router.update(901, Optional.of(ray), Set.of(PointerButton.PRIMARY)),
                "the outer update is superseded by the nested replacement update");

            assertEquals(0, replacementDowns.get(),
                "a button held across instance removal must not synthesize a new press");
            assertTrue(replacementMoves.get() > 0,
                "the replacement scene receives movement through its own router");
            assertEquals(retiredMovesBeforeRemoval, retiredMoves.get(),
                "capture from the retired router must not receive replacement-scene movement");

            assertTrue(router.update(901, Optional.of(ray), Set.of()));
            assertEquals(0, replacementDowns.get());
            assertTrue(router.update(901, Optional.of(ray), Set.of(PointerButton.PRIMARY)));
            assertEquals(1, replacementDowns.get(),
                "a fresh press after a complete release starts a new sequence on the replacement");
            assertEquals(retiredMovesBeforeRemoval, retiredMoves.get());
        }

        runtime.close();
        retiringRoot.close();
        replacementRoot.close();
    }

}
