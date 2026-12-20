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
            assertFalse(router.update(41, Optional.of(ray), Set.of()));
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
            assertTrue(events.contains("pointer-cancel"));
            assertTrue(events.contains("focus-lost"));
            assertTrue(events.contains("second-focus-gained"));
            assertTrue(events.contains("second-pointer-down"));
        }

        runtime.close();
        firstRoot.close();
        secondRoot.close();
    }
}
