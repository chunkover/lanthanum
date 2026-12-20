package dev.chunkover.lanthanum.core.ui;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.math.Ray3;
import dev.chunkover.lanthanum.core.math.Transform3;
import dev.chunkover.lanthanum.core.math.Vec3;
import dev.chunkover.lanthanum.core.placement.PlacementContext;
import dev.chunkover.lanthanum.core.placement.WorldPlacement;
import dev.chunkover.lanthanum.core.runtime.SpatialRuntime;
import dev.chunkover.lanthanum.core.scene.SpatialNode;
import dev.chunkover.lanthanum.core.ui.event.PointerButton;
import dev.chunkover.lanthanum.core.ui.event.PointerEventData;
import dev.chunkover.lanthanum.core.ui.event.UiEventType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class SpatialRuntimeFocusInputIntegrationTest {
    @Test
    void focusGainedCallbackCanSupersedeThePointerPressThatRequestedFocus() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement()
            .setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement()
            .setBounds(new Bounds2(0, 0, 100, 100))
            .setFocusable(true);
        root.addChild(target);

        SpatialNode surface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(new Vec3(0, 0, 1),
                dev.chunkover.lanthanum.core.math.Quaternion.IDENTITY, Vec3.ONE));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        Ray3 ray = new Ray3(new Vec3(0, 0, 2), new Vec3(0, 0, -1));
        AtomicReference<SpatialRuntimeInputRouter> routerRef = new AtomicReference<>();
        List<UiEventType> events = new ArrayList<>();
        target.addEventListener(UiEventType.FOCUS_GAINED, false, event -> {
            events.add(event.type());
            // A nested sample with no held buttons supersedes the outer press.
            assertFalse(routerRef.get().update(
                41, Optional.empty(), Set.of()
            ));
        });
        target.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add(event.type()));
        target.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add(event.type()));

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime);
             SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(
                 runtime, element -> focus.requestFocus(element)
             )) {
            routerRef.set(router);
            assertFalse(router.update(
                41, Optional.of(ray), Set.of(PointerButton.PRIMARY)
            ));
            assertSame(target, focus.focused().orElseThrow());
            assertEquals(List.of(
                UiEventType.FOCUS_GAINED,
                UiEventType.POINTER_CANCEL
            ), events);
            assertTrue(router.update(41, Optional.of(ray), Set.of()),
                "the pointer can resume hover routing after the superseded press was cancelled");
        }

        runtime.close();
        root.close();
    }


    @Test
    void pointerCancellationAndFocusLossCanReenterOnAnotherPointer() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement firstRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement firstTarget = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setFocusable(true);
        firstRoot.addChild(firstTarget);
        SpatialNode firstSurface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(new Vec3(-2, 0, 1),
                dev.chunkover.lanthanum.core.math.Quaternion.IDENTITY, Vec3.ONE));
        firstSurface.setUiRoot(firstRoot);
        instance.scene().root().addChild(firstSurface);

        UiElement secondRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement secondTarget = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setFocusable(true);
        secondRoot.addChild(secondTarget);
        SpatialNode secondSurface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(new Vec3(2, 0, 1),
                dev.chunkover.lanthanum.core.math.Quaternion.IDENTITY, Vec3.ONE));
        secondSurface.setUiRoot(secondRoot);
        instance.scene().root().addChild(secondSurface);

        Ray3 firstRay = new Ray3(new Vec3(-2, 0, 2), new Vec3(0, 0, -1));
        Ray3 secondRay = new Ray3(new Vec3(2, 0, 2), new Vec3(0, 0, -1));
        AtomicReference<SpatialRuntimeInputRouter> routerRef = new AtomicReference<>();
        List<String> events = new ArrayList<>();

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime);
             SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(
                 runtime, element -> focus.requestFocus(element)
             )) {
            routerRef.set(router);
            firstTarget.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
                events.add("pointer-cancel");
                assertTrue(focus.requestFocus(secondTarget));
            });
            firstTarget.addEventListener(UiEventType.FOCUS_LOST, false, event -> {
                events.add("focus-lost");
                assertTrue(routerRef.get().update(
                    56, Optional.of(secondRay), Set.of(PointerButton.PRIMARY)
                ));
            });
            secondTarget.addEventListener(UiEventType.FOCUS_GAINED, false,
                event -> events.add("second-focus-gained"));
            secondTarget.addEventListener(UiEventType.POINTER_DOWN, false,
                event -> events.add("second-pointer-down"));

            assertTrue(router.update(55, Optional.of(firstRay), Set.of(PointerButton.PRIMARY)));
            assertTrue(focus.requestFocus(firstTarget));
            assertTrue(router.cancel(55));

            assertSame(secondTarget, focus.focused().orElseThrow());
            assertEquals(List.of(
                "pointer-cancel",
                "focus-lost",
                "second-focus-gained",
                "second-pointer-down"
            ), events);
        }

        runtime.close();
        firstRoot.close();
        secondRoot.close();
    }


    @Test
    void focusImeKeyAndPointerCaptureRemainConsistentAcrossReentrantRootReplacement() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement()
            .setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement captured = new UiElement()
            .setBounds(new Bounds2(0, 0, 50, 100))
            .setFocusable(true)
            .setAcceptsTextInput(true);
        UiElement sibling = new UiElement().setBounds(new Bounds2(50, 0, 100, 100));
        root.addChild(captured).addChild(sibling);

        SpatialNode surface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(new Vec3(0, 0, 1),
                dev.chunkover.lanthanum.core.math.Quaternion.IDENTITY, Vec3.ONE));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        Ray3 leftRay = new Ray3(new Vec3(-0.5, 0, 2), new Vec3(0, 0, -1));
        Ray3 rightRay = new Ray3(new Vec3(0.5, 0, 2), new Vec3(0, 0, -1));
        var key = new dev.chunkover.lanthanum.core.ui.event.KeyEventData(
            dev.chunkover.lanthanum.core.ui.event.KeyCode.named("KEY_A"), Set.of(),
            dev.chunkover.lanthanum.core.ui.event.KeyEventData.KeyLocation.STANDARD, false);
        List<String> events = new ArrayList<>();
        AtomicReference<SpatialRuntimeInputRouter> routerRef = new AtomicReference<>();
        SpatialRuntimeFocusManager[] focusRef = new SpatialRuntimeFocusManager[1];
        boolean[] replacementStarted = { false };

        captured.addEventListener(UiEventType.KEY_CANCEL, false,
            event -> events.add("key-cancel"));
        captured.addEventListener(UiEventType.KEY_DOWN, false,
            event -> events.add("key-down"));
        captured.addEventListener(UiEventType.KEY_UP, false,
            event -> events.add("key-up"));
        captured.addEventListener(UiEventType.TEXT_INPUT, false, event -> {
            var text = (dev.chunkover.lanthanum.core.ui.event.TextInputEventData) event.payload();
            events.add("text-" + text.type());
        });
        captured.addEventListener(UiEventType.FOCUS_LOST, false, event -> {
            events.add("focus-lost");
            if (!replacementStarted[0]) {
                assertFalse(routerRef.get().update(77, Optional.empty(), Set.of()));
            }
        });
        captured.addEventListener(UiEventType.FOCUS_GAINED, false,
            event -> events.add("focus-gained"));
        captured.addEventListener(UiEventType.POINTER_DOWN, false, event -> {
            events.add("pointer-down");
            assertTrue(routerRef.get().capturePointer(77, captured));
        });
        captured.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("pointer-cancel");
            if (!replacementStarted[0]) {
                replacementStarted[0] = true;
                // Publish a complete released-button snapshot after the old
                // registration has cancelled the pointer, before starting a
                // fresh press on the replacement registration.
                assertFalse(routerRef.get().update(77, Optional.empty(), Set.of()));
                surface.setUiRoot(root);
                assertTrue(focusRef[0].requestFocus(captured));
                assertTrue(focusRef[0].dispatchKeyDown(key));
                assertTrue(focusRef[0].dispatchTextInput(
                    dev.chunkover.lanthanum.core.ui.event.TextInputEventData.composition("新", 1, 1)
                ));
                assertTrue(routerRef.get().update(77, Optional.of(leftRay), Set.of(PointerButton.PRIMARY)));
            }
        });
        captured.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> events.add("captured-pointer-move"));
        sibling.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> events.add("sibling-pointer-move"));

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime);
             SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(
                 runtime, element -> focus.requestFocus(element)
             )) {
            focusRef[0] = focus;
            routerRef.set(router);
            assertTrue(focus.requestFocus(captured));
            assertTrue(focus.dispatchKeyDown(key));
            assertTrue(focus.dispatchTextInput(
                dev.chunkover.lanthanum.core.ui.event.TextInputEventData.composition("旧", 1, 1)
            ));
            assertTrue(router.update(77, Optional.of(leftRay), Set.of(PointerButton.PRIMARY)));
            events.clear();

            surface.setUiRoot(null);
            focus.synchronize();

            assertSame(captured, focus.focused().orElseThrow());
            assertEquals(List.of(
                "key-cancel",
                "text-CANCEL",
                "focus-lost",
                "pointer-cancel",
                "focus-gained",
                "key-down",
                "text-COMPOSITION_UPDATE",
                "captured-pointer-move",
                "pointer-down"
            ), events);

            assertTrue(focus.dispatchKeyUp(key));
            assertTrue(focus.dispatchTextInput(
                dev.chunkover.lanthanum.core.ui.event.TextInputEventData.committed("確定")
            ));
            assertTrue(router.update(77, Optional.of(rightRay), Set.of(PointerButton.PRIMARY)));
            assertEquals("captured-pointer-move", events.get(events.size() - 1));
            assertFalse(events.contains("sibling-pointer-move"));
        }

        runtime.close();
        root.close();
    }


    @Test
    void simultaneousPointersKeepIndependentCaptureAndCrossCancellationIsIsolated() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement left = new UiElement().setBounds(new Bounds2(0, 0, 50, 100));
        UiElement right = new UiElement().setBounds(new Bounds2(50, 0, 50, 100));
        root.addChild(left).addChild(right);
        SpatialNode surface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(new Vec3(0, 0, 1),
                dev.chunkover.lanthanum.core.math.Quaternion.IDENTITY, Vec3.ONE));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        Ray3 leftRay = new Ray3(new Vec3(-0.5, 0, 2), new Vec3(0, 0, -1));
        Ray3 rightRay = new Ray3(new Vec3(0.5, 0, 2), new Vec3(0, 0, -1));
        List<String> events = new ArrayList<>();
        AtomicReference<SpatialRuntimeInputRouter> routerRef = new AtomicReference<>();
        boolean[] cascade = { false };

        left.addEventListener(UiEventType.POINTER_DOWN, false, event -> {
            int id = ((PointerEventData) event.payload()).pointerId();
            events.add("left-down:" + id);
            assertTrue(routerRef.get().capturePointer(id, left));
        });
        right.addEventListener(UiEventType.POINTER_DOWN, false, event -> {
            int id = ((PointerEventData) event.payload()).pointerId();
            events.add("right-down:" + id);
            assertTrue(routerRef.get().capturePointer(id, right));
        });
        left.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> events.add("left-move:" + ((PointerEventData) event.payload()).pointerId()));
        right.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> events.add("right-move:" + ((PointerEventData) event.payload()).pointerId()));
        left.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            int id = ((PointerEventData) event.payload()).pointerId();
            events.add("left-cancel:" + id);
            if (id == 101 && !cascade[0]) {
                cascade[0] = true;
                assertTrue(routerRef.get().cancel(202));
                // Recreate pointer 101 while its old cancellation callback is
                // still on the stack. The outer cancellation must not erase it.
                assertTrue(routerRef.get().update(
                    101, Optional.of(rightRay), Set.of(PointerButton.PRIMARY)
                ));
            }
        });
        right.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("right-cancel:" + ((PointerEventData) event.payload()).pointerId()));

        try (SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(runtime)) {
            routerRef.set(router);
            assertTrue(router.update(101, Optional.of(leftRay), Set.of(PointerButton.PRIMARY)));
            assertTrue(router.update(202, Optional.of(rightRay), Set.of(PointerButton.PRIMARY)));

            assertTrue(router.update(101, Optional.of(rightRay), Set.of(PointerButton.PRIMARY)));
            assertTrue(router.update(202, Optional.of(leftRay), Set.of(PointerButton.PRIMARY)));
            assertTrue(events.contains("left-move:101"));
            assertTrue(events.contains("right-move:202"));

            assertTrue(router.cancel(101));
            assertTrue(cascade[0]);
            assertTrue(events.contains("left-cancel:101"));
            assertTrue(events.contains("right-cancel:202"));

            // Pointer 202 was cancelled by the callback, while the new
            // pointer-101 state created reentrantly must remain active.
            assertTrue(events.contains("right-down:101"));
            assertTrue(router.update(101, Optional.of(leftRay), Set.of(PointerButton.PRIMARY)));
            assertEquals("right-move:101", events.get(events.size() - 1));
            assertFalse(router.cancel(202));
        }

        runtime.close();
        root.close();
    }


    @Test
    void simultaneousPointerPressesShareOneRuntimeKeyboardFocusOwner() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement left = new UiElement().setBounds(new Bounds2(0, 0, 50, 100))
            .setFocusable(true);
        UiElement right = new UiElement().setBounds(new Bounds2(50, 0, 50, 100))
            .setFocusable(true);
        root.addChild(left).addChild(right);
        SpatialNode surface = new SpatialNode()
            .setSurfaceBounds(new Bounds2(-1, -1, 1, 1))
            .setLocalTransform(new Transform3(new Vec3(0, 0, 1),
                dev.chunkover.lanthanum.core.math.Quaternion.IDENTITY, Vec3.ONE));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        Ray3 leftRay = new Ray3(new Vec3(-0.5, 0, 2), new Vec3(0, 0, -1));
        Ray3 rightRay = new Ray3(new Vec3(0.5, 0, 2), new Vec3(0, 0, -1));
        var key = new dev.chunkover.lanthanum.core.ui.event.KeyEventData(
            dev.chunkover.lanthanum.core.ui.event.KeyCode.named("KEY_B"), Set.of(),
            dev.chunkover.lanthanum.core.ui.event.KeyEventData.KeyLocation.STANDARD, false);
        List<String> events = new ArrayList<>();
        left.addEventListener(UiEventType.FOCUS_GAINED, false,
            event -> events.add("left-focus"));
        left.addEventListener(UiEventType.FOCUS_LOST, false,
            event -> events.add("left-blur"));
        left.addEventListener(UiEventType.KEY_DOWN, false,
            event -> events.add("left-key"));
        right.addEventListener(UiEventType.FOCUS_GAINED, false,
            event -> events.add("right-focus"));
        right.addEventListener(UiEventType.KEY_DOWN, false,
            event -> events.add("right-key"));
        right.addEventListener(UiEventType.KEY_UP, false,
            event -> events.add("right-key-up"));

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime);
             SpatialRuntimeInputRouter router = new SpatialRuntimeInputRouter(
                 runtime, element -> focus.requestFocus(element)
             )) {
            assertTrue(router.update(301, Optional.of(leftRay), Set.of(PointerButton.PRIMARY)));
            assertSame(left, focus.focused().orElseThrow());
            assertTrue(router.update(302, Optional.of(rightRay), Set.of(PointerButton.PRIMARY)));
            assertSame(right, focus.focused().orElseThrow());
            assertEquals(List.of("left-focus", "left-blur", "right-focus"), events);

            assertTrue(focus.dispatchKeyDown(key));
            assertTrue(focus.dispatchKeyUp(key));
            assertEquals(List.of(
                "left-focus", "left-blur", "right-focus", "right-key", "right-key-up"
            ), events);
            assertFalse(events.contains("left-key"));
        }

        runtime.close();
        root.close();
    }
}
