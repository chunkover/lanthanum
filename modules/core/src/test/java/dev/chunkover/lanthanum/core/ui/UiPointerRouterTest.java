package dev.chunkover.lanthanum.core.ui;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.ui.event.PointerButton;
import dev.chunkover.lanthanum.core.ui.event.PointerEventData;
import dev.chunkover.lanthanum.core.ui.event.PointerSource;
import dev.chunkover.lanthanum.core.ui.event.UiEventType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class UiPointerRouterTest {
    @Test
    void constructorRejectsNullDependenciesAndFocusHandler() {
        UiHitTester hitTester = new UiHitTester();
        dev.chunkover.lanthanum.core.ui.event.UiEventDispatcher dispatcher =
            new dev.chunkover.lanthanum.core.ui.event.UiEventDispatcher();

        assertThrows(NullPointerException.class,
            () -> new UiPointerRouter(null, dispatcher));
        assertThrows(NullPointerException.class,
            () -> new UiPointerRouter(hitTester, null));
        assertThrows(NullPointerException.class,
            () -> new UiPointerRouter(hitTester, dispatcher, 4.0, null));
    }

    @Test
    void constructorRequiresFiniteNonNegativeDragThreshold() {
        UiHitTester hitTester = new UiHitTester();
        dev.chunkover.lanthanum.core.ui.event.UiEventDispatcher dispatcher =
            new dev.chunkover.lanthanum.core.ui.event.UiEventDispatcher();

        assertThrows(IllegalArgumentException.class,
            () -> new UiPointerRouter(hitTester, dispatcher, -0.001));
        assertThrows(IllegalArgumentException.class,
            () -> new UiPointerRouter(hitTester, dispatcher, Double.NaN));
        assertThrows(IllegalArgumentException.class,
            () -> new UiPointerRouter(hitTester, dispatcher, Double.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class,
            () -> new UiPointerRouter(hitTester, dispatcher, Double.NEGATIVE_INFINITY));

        assertDoesNotThrow(() -> new UiPointerRouter(hitTester, dispatcher, 0.0).close());
        assertDoesNotThrow(() -> new UiPointerRouter(hitTester, dispatcher, 4.0).close());
    }

    @Test
    void zeroDragThresholdRequiresActualPointerDisplacement() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 50, 50));
        root.addChild(target);
        List<UiEventType> events = new ArrayList<>();
        target.addEventListener(UiEventType.DRAG_START, false,
            event -> events.add(event.type()));
        target.addEventListener(UiEventType.DRAG_MOVE, false,
            event -> events.add(event.type()));
        target.addEventListener(UiEventType.CLICK, false,
            event -> events.add(event.type()));

        try (UiPointerRouter router = new UiPointerRouter(
            new UiHitTester(), new dev.chunkover.lanthanum.core.ui.event.UiEventDispatcher(),
            0.0
        )) {
            router.press(root, PointerEventData.button(2001, 10, 10, PointerButton.PRIMARY));
            router.move(root, PointerEventData.position(2001, 10, 10));
            assertTrue(events.isEmpty(),
                "a zero-displacement sample must not start a drag, even with a zero threshold");

            router.move(root, PointerEventData.position(2001, 10.001, 10));
            assertEquals(List.of(UiEventType.DRAG_START, UiEventType.DRAG_MOVE), events);
            router.release(root,
                PointerEventData.button(2001, 10.001, 10, PointerButton.PRIMARY));
            assertEquals(List.of(
                UiEventType.DRAG_START, UiEventType.DRAG_MOVE
            ), events, "release must not synthesize an additional DRAG_MOVE");
        }

        root.close();
    }

    @Test
    void dragThresholdComparisonDoesNotOverflowForLargeFiniteValues() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 50, 50));
        root.addChild(target);
        List<UiEventType> events = new ArrayList<>();
        target.addEventListener(UiEventType.DRAG_START, false,
            event -> events.add(event.type()));

        try (UiPointerRouter router = new UiPointerRouter(
            new UiHitTester(), new dev.chunkover.lanthanum.core.ui.event.UiEventDispatcher(),
            1.0e200
        )) {
            assertEquals(java.util.Optional.of(target), router.press(root,
                PointerEventData.button(2000, 10, 10, PointerButton.PRIMARY)));

            // Squaring either value overflows to infinity. The actual movement
            // is still below the finite threshold and must not start a drag.
            router.move(root, PointerEventData.position(2000, 1.0e199, 10));
            assertTrue(events.isEmpty());

            // A movement equal to the threshold must start the drag.
            router.move(root, PointerEventData.position(2000, 1.0e200, 10));
            assertEquals(List.of(UiEventType.DRAG_START), events);
        }

        root.close();
    }

    @Test
    void updatesHoverAndDispatchesPointerMovement() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement button = new UiElement().setBounds(new Bounds2(10, 10, 50, 50));
        root.addChild(button);
        List<UiEventType> events = new ArrayList<>();
        button.addEventListener(UiEventType.POINTER_ENTER, false,
            event -> events.add(event.type()));
        button.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> events.add(event.type()));
        button.addEventListener(UiEventType.POINTER_EXIT, false,
            event -> events.add(event.type()));

        try (UiPointerRouter router = new UiPointerRouter()) {
            assertSame(button, router.move(root, PointerEventData.position(0, 20, 20)).orElseThrow());
            router.move(root, PointerEventData.position(0, 25, 25));
            router.move(root, PointerEventData.position(0, 80, 80));
        }

        assertEquals(List.of(
            UiEventType.POINTER_ENTER,
            UiEventType.POINTER_MOVE,
            UiEventType.POINTER_MOVE,
            UiEventType.POINTER_EXIT
        ), events);
        root.close();
    }

    @Test
    void pointerMoveInvalidatingPressedTargetCancelsBeforeDragEvents() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement button = new UiElement().setBounds(new Bounds2(0, 0, 50, 50));
        root.addChild(button);
        List<UiEventType> events = new ArrayList<>();
        button.addEventListener(UiEventType.POINTER_MOVE, false, event -> {
            events.add(event.type());
            root.removeChild(button);
        });
        for (UiEventType type : List.of(
            UiEventType.POINTER_CANCEL, UiEventType.DRAG_START, UiEventType.DRAG_MOVE
        )) {
            button.addEventListener(type, false, event -> events.add(event.type()));
        }

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(901, 10, 10, PointerButton.PRIMARY));
            assertTrue(router.move(root, PointerEventData.position(901, 20, 10)).isEmpty(),
                "move must stop when POINTER_MOVE invalidates the active press target");
        }

        assertEquals(List.of(UiEventType.POINTER_MOVE, UiEventType.POINTER_CANCEL), events);
        root.close();
    }

    @Test
    void dragStartInvalidatingPressedTargetCancelsBeforePointerUp() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement button = new UiElement().setBounds(new Bounds2(0, 0, 50, 50));
        root.addChild(button);
        List<UiEventType> events = new ArrayList<>();
        button.addEventListener(UiEventType.DRAG_START, false, event -> {
            events.add(event.type());
            root.removeChild(button);
        });
        for (UiEventType type : List.of(
            UiEventType.POINTER_CANCEL, UiEventType.POINTER_UP,
            UiEventType.DRAG_END, UiEventType.CLICK
        )) {
            button.addEventListener(type, false, event -> events.add(event.type()));
        }

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(900, 10, 10, PointerButton.PRIMARY));
            assertTrue(router.release(root,
                PointerEventData.button(900, 20, 10, PointerButton.PRIMARY)).isEmpty(),
                "release must stop when DRAG_START invalidates the active press target");
        }

        assertEquals(List.of(UiEventType.DRAG_START, UiEventType.POINTER_CANCEL), events);
        root.close();
    }

    @Test
    void dragStartInvalidatingPressedTargetCancelsBeforeDragMove() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement button = new UiElement().setBounds(new Bounds2(0, 0, 50, 50));
        root.addChild(button);
        List<UiEventType> events = new ArrayList<>();
        button.addEventListener(UiEventType.DRAG_START, false, event -> {
            events.add(event.type());
            root.removeChild(button);
        });
        for (UiEventType type : List.of(UiEventType.POINTER_CANCEL, UiEventType.DRAG_MOVE)) {
            button.addEventListener(type, false, event -> events.add(event.type()));
        }

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(902, 10, 10, PointerButton.PRIMARY));
            assertTrue(router.move(root, PointerEventData.position(902, 20, 10)).isEmpty(),
                "drag must stop when DRAG_START invalidates the pressed target");
        }

        assertEquals(List.of(UiEventType.DRAG_START, UiEventType.POINTER_CANCEL), events);
        root.close();
    }

    @Test
    void clickRequiresPressAndReleaseOnSameTarget() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement first = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement second = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        root.addChild(first).addChild(second);
        List<String> events = new ArrayList<>();
        first.addEventListener(UiEventType.POINTER_DOWN, false, event -> events.add("down"));
        first.addEventListener(UiEventType.POINTER_UP, false, event -> events.add("up"));
        first.addEventListener(UiEventType.CLICK, false, event -> events.add("click"));

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(0, 10, 10, PointerButton.PRIMARY));
            router.release(root, PointerEventData.button(0, 12, 12, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(0, 10, 10, PointerButton.PRIMARY));
            router.release(root, PointerEventData.button(0, 60, 10, PointerButton.PRIMARY));
        }

        assertEquals(List.of("down", "up", "click", "down"), events);
        root.close();
    }

    @Test
    void cancellationNotifiesPressedAndHoveredTargets() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement button = new UiElement().setBounds(new Bounds2(0, 0, 50, 50));
        root.addChild(button);
        List<UiEventType> events = new ArrayList<>();
        button.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add(event.type()));
        button.addEventListener(UiEventType.POINTER_EXIT, false,
            event -> events.add(event.type()));

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(2, 10, 10, PointerButton.SECONDARY));
            assertTrue(router.cancel(2));
            assertFalse(router.cancel(2));
        }

        assertEquals(List.of(UiEventType.POINTER_EXIT, UiEventType.POINTER_CANCEL), events);
        root.close();
    }

    @Test
    void aNewPressCancelsAnUnreleasedPress() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement button = new UiElement().setBounds(new Bounds2(0, 0, 50, 50));
        root.addChild(button);
        List<UiEventType> events = new ArrayList<>();
        button.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add(event.type()));
        button.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add(event.type()));

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(0, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(0, 10, 10, PointerButton.PRIMARY));
            router.release(root, PointerEventData.button(0, 10, 10, PointerButton.PRIMARY));
        }

        assertEquals(List.of(UiEventType.POINTER_DOWN, UiEventType.POINTER_CANCEL,
            UiEventType.POINTER_DOWN), events);
        root.close();
    }

    @Test
    void pointerCaptureReceivesMoveAndReleaseOutsideOriginalHitTarget() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement captured = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement other = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        root.addChild(captured).addChild(other);
        List<UiEventType> capturedEvents = new ArrayList<>();
        captured.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> capturedEvents.add(event.type()));
        captured.addEventListener(UiEventType.POINTER_UP, false,
            event -> capturedEvents.add(event.type()));

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(7, 10, 10, PointerButton.PRIMARY));
            assertTrue(router.capturePointer(7, captured));
            assertSame(other, router.move(root, PointerEventData.position(7, 60, 10)).orElseThrow());
            assertTrue(router.releasePointerCapture(7));
            router.move(root, PointerEventData.position(7, 60, 10));
            router.release(root, PointerEventData.button(7, 60, 10, PointerButton.PRIMARY));
        }

        assertEquals(List.of(UiEventType.POINTER_MOVE), capturedEvents);
        root.close();
    }

    @Test
    void captureRejectsElementsOutsideActiveRoot() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        UiElement external = new UiElement();
        try (UiPointerRouter router = new UiPointerRouter()) {
            router.move(root, PointerEventData.position(1, 5, 5));
            assertFalse(router.capturePointer(1, external));
            assertFalse(router.releasePointerCapture(1));
        }
        root.close();
        external.close();
    }

    @Test
    void supersedingPressCancelsAndReleasesPreviousCapture() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement first = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement captured = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        root.addChild(first).addChild(captured);
        List<String> events = new ArrayList<>();
        first.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("first"));
        captured.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("captured"));

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(8, 10, 10, PointerButton.PRIMARY));
            assertTrue(router.capturePointer(8, captured));
            router.press(root, PointerEventData.button(8, 10, 10, PointerButton.PRIMARY));
            router.release(root, PointerEventData.button(8, 10, 10, PointerButton.PRIMARY));
        }

        assertEquals(List.of("first", "captured"), events);
        root.close();
    }

    @Test
    void cancelNotifiesDistinctCapturedTarget() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement pressed = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement capture = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        root.addChild(pressed).addChild(capture);
        List<String> events = new ArrayList<>();
        pressed.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("pressed"));
        capture.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("capture"));

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(3, 10, 10, PointerButton.PRIMARY));
            assertTrue(router.capturePointer(3, capture));
            assertTrue(router.cancel(3));
        }

        assertEquals(List.of("pressed", "capture"), events);
        root.close();
    }

    @Test
    void dragLifecycleUsesThresholdAndSuppressesClick() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 60, 60));
        root.addChild(target);
        List<UiEventType> events = new ArrayList<>();
        List<PointerSource> sources = new ArrayList<>();
        for (UiEventType type : List.of(
            UiEventType.DRAG_START, UiEventType.DRAG_MOVE,
            UiEventType.DRAG_END, UiEventType.CLICK
        )) {
            target.addEventListener(type, false, event -> {
                events.add(event.type());
                sources.add(((PointerEventData) event.payload()).source());
            });
        }

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(
                4, PointerSource.CONTROLLER, 10, 10, PointerButton.PRIMARY
            ));
            router.move(root, PointerEventData.position(4, PointerSource.CONTROLLER, 12, 10));
            router.move(root, PointerEventData.position(4, PointerSource.CONTROLLER, 15, 10));
            router.move(root, PointerEventData.position(4, PointerSource.CONTROLLER, 16, 10));
            router.release(root, PointerEventData.button(
                4, PointerSource.CONTROLLER, 16, 10, PointerButton.PRIMARY
            ));
        }

        assertEquals(List.of(
            UiEventType.DRAG_START,
            UiEventType.DRAG_MOVE,
            UiEventType.DRAG_MOVE,
            UiEventType.DRAG_END
        ), events);
        assertEquals(List.of(
            PointerSource.CONTROLLER, PointerSource.CONTROLLER,
            PointerSource.CONTROLLER, PointerSource.CONTROLLER
        ), sources);
        root.close();
    }

    @Test
    void movementBelowDragThresholdStillProducesClick() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 60, 60));
        root.addChild(target);
        int[] clicks = {0};
        target.addEventListener(UiEventType.CLICK, false, event -> clicks[0]++);

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(5, 10, 10, PointerButton.PRIMARY));
            router.move(root, PointerEventData.position(5, 12, 10));
            router.release(root, PointerEventData.button(5, 12, 10, PointerButton.PRIMARY));
        }

        assertEquals(1, clicks[0]);
        root.close();
    }

    @Test
    void releaseBeyondThresholdWithoutMoveStillSuppressesClick() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 60, 60));
        root.addChild(target);
        List<UiEventType> events = new ArrayList<>();
        target.addEventListener(UiEventType.DRAG_START, false,
            event -> events.add(event.type()));
        target.addEventListener(UiEventType.DRAG_END, false,
            event -> events.add(event.type()));
        target.addEventListener(UiEventType.CLICK, false,
            event -> events.add(event.type()));

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(9, 10, 10, PointerButton.PRIMARY));
            router.release(root, PointerEventData.button(9, 20, 10, PointerButton.PRIMARY));
        }

        assertEquals(List.of(UiEventType.DRAG_START, UiEventType.DRAG_END), events);
        root.close();
    }

    @Test
    void simultaneousButtonsKeepIndependentPressAndClickLifecycles() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement primaryTarget = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement secondaryTarget = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        root.addChild(primaryTarget).addChild(secondaryTarget);
        List<String> events = new ArrayList<>();
        for (UiEventType type : List.of(
            UiEventType.POINTER_DOWN, UiEventType.POINTER_UP, UiEventType.CLICK
        )) {
            primaryTarget.addEventListener(type, false, event -> {
                PointerEventData data = (PointerEventData) event.payload();
                events.add("primary:" + type + ":" + data.button());
            });
            secondaryTarget.addEventListener(type, false, event -> {
                PointerEventData data = (PointerEventData) event.payload();
                events.add("secondary:" + type + ":" + data.button());
            });
        }

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(0, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(0, 60, 10, PointerButton.SECONDARY));
            router.release(root, PointerEventData.button(0, 10, 10, PointerButton.PRIMARY));
            router.release(root, PointerEventData.button(0, 60, 10, PointerButton.SECONDARY));
        }

        assertEquals(List.of(
            "primary:POINTER_DOWN:PRIMARY",
            "secondary:POINTER_DOWN:SECONDARY",
            "primary:POINTER_UP:PRIMARY",
            "primary:CLICK:PRIMARY",
            "secondary:POINTER_UP:SECONDARY",
            "secondary:CLICK:SECONDARY"
        ), events);
        root.close();
    }

    @Test
    void tracksPointersIndependently() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement first = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement second = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        root.addChild(first).addChild(second);

        try (UiPointerRouter router = new UiPointerRouter()) {
            assertSame(first, router.move(root, PointerEventData.position(1, 10, 10)).orElseThrow());
            assertSame(second, router.move(root, PointerEventData.position(2, 60, 10)).orElseThrow());
            assertTrue(router.cancel(1));
            assertFalse(router.cancel(1));
            assertTrue(router.cancel(2));
        }
        root.close();
    }

    @Test
    void invalidatedPressIsCancelledAndCannotReleaseToAnUnrelatedTarget() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement pressed = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement underPointer = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        root.addChild(pressed).addChild(underPointer);
        List<String> events = new ArrayList<>();
        pressed.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("pressed:cancel"));
        underPointer.addEventListener(UiEventType.POINTER_UP, false,
            event -> events.add("other:up"));

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(10, 10, 10, PointerButton.PRIMARY));
            pressed.setEnabled(false);
            router.move(root, PointerEventData.position(10, 60, 10));
            router.release(root, PointerEventData.button(10, 60, 10, PointerButton.PRIMARY));
        }

        assertEquals(List.of("pressed:cancel"), events);
        root.close();
    }

    @Test
    void invalidatedCaptureIsCancelledBeforeFurtherPointerDelivery() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement pressed = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement captured = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        root.addChild(pressed).addChild(captured);
        List<UiEventType> captureEvents = new ArrayList<>();
        captured.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> captureEvents.add(event.type()));
        captured.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> captureEvents.add(event.type()));

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(11, 10, 10, PointerButton.PRIMARY));
            assertTrue(router.capturePointer(11, captured));
            captured.setVisible(false);
            router.move(root, PointerEventData.position(11, 60, 10));
        }

        assertEquals(List.of(UiEventType.POINTER_CANCEL), captureEvents);
        root.close();
    }

    @Test
    void invalidatedCapturedPressReceivesOnlyOneCancellation() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        root.addChild(target);
        List<UiEventType> events = new ArrayList<>();
        target.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add(event.type()));

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(12, 10, 10, PointerButton.PRIMARY));
            assertTrue(router.capturePointer(12, target));
            target.setEnabled(false);
            router.move(root, PointerEventData.position(12, 60, 60));
        }

        assertEquals(List.of(UiEventType.POINTER_CANCEL), events);
        root.close();
    }

    @Test
    void detachingCaptureTargetCancelsCaptureWithoutCancellingOriginalPress() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement pressed = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement captured = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        root.addChild(pressed).addChild(captured);
        List<String> events = new ArrayList<>();
        captured.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("capture:cancel"));
        captured.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> events.add("capture:move"));
        pressed.addEventListener(UiEventType.POINTER_UP, false,
            event -> events.add("pressed:up"));

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(30, 10, 10, PointerButton.PRIMARY));
            assertTrue(router.capturePointer(30, captured));
            root.removeChild(captured);

            router.move(root, PointerEventData.position(30, 60, 60));
            router.release(root, PointerEventData.button(30, 60, 60, PointerButton.PRIMARY));
        }

        assertEquals(List.of("capture:cancel"), events);
        root.close();
        captured.close();
    }

    @Test
    void reparentingCaptureTargetWithinActiveRootPreservesCapture() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement firstParent = new UiElement();
        UiElement secondParent = new UiElement();
        UiElement pressed = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement captured = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        root.addChild(firstParent).addChild(secondParent).addChild(pressed);
        firstParent.addChild(captured);
        List<UiEventType> events = new ArrayList<>();
        captured.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> events.add(event.type()));
        captured.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add(event.type()));

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(31, 10, 10, PointerButton.PRIMARY));
            assertTrue(router.capturePointer(31, captured));
            secondParent.addChild(captured);
            router.move(root, PointerEventData.position(31, 60, 60));
            assertTrue(router.releasePointerCapture(31));
        }

        assertSame(secondParent, captured.parent());
        assertEquals(List.of(UiEventType.POINTER_MOVE), events);
        root.close();
    }

    @Test
    void movingCaptureTargetOutsideActiveRootCancelsCapture() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement externalRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        UiElement pressed = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement captured = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        root.addChild(pressed).addChild(captured);
        List<UiEventType> events = new ArrayList<>();
        captured.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add(event.type()));
        captured.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> events.add(event.type()));

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(32, 10, 10, PointerButton.PRIMARY));
            assertTrue(router.capturePointer(32, captured));
            externalRoot.addChild(captured);
            router.move(root, PointerEventData.position(32, 60, 60));
        }

        assertSame(externalRoot, captured.parent());
        assertEquals(List.of(UiEventType.POINTER_CANCEL), events);
        root.close();
        externalRoot.close();
    }

    @Test
    void disposingCaptureTargetClearsCaptureWithoutDeliveringFurtherEvents() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement pressed = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement captured = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        root.addChild(pressed).addChild(captured);
        List<UiEventType> events = new ArrayList<>();
        captured.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> events.add(event.type()));
        captured.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add(event.type()));

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(33, 10, 10, PointerButton.PRIMARY));
            assertTrue(router.capturePointer(33, captured));
            captured.close();
            assertDoesNotThrow(() ->
                router.move(root, PointerEventData.position(33, 60, 60))
            );
        }

        assertEquals(List.of(), events);
        root.close();
    }

    @Test
    void reentrantCancellationDuringCaptureInvalidationAbortsCurrentMove() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement pressed = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement captured = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        UiElement underPointer = new UiElement().setBounds(new Bounds2(50, 50, 90, 90));
        root.addChild(pressed).addChild(captured).addChild(underPointer);
        List<String> events = new ArrayList<>();

        try (UiPointerRouter router = new UiPointerRouter()) {
            captured.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
                events.add("capture:cancel");
                router.cancel(34);
            });
            pressed.addEventListener(UiEventType.POINTER_CANCEL, false,
                event -> events.add("pressed:cancel"));
            underPointer.addEventListener(UiEventType.POINTER_ENTER, false,
                event -> events.add("under:pointer-enter"));
            underPointer.addEventListener(UiEventType.POINTER_MOVE, false,
                event -> events.add("under:pointer-move"));

            router.press(root, PointerEventData.button(34, 10, 10, PointerButton.PRIMARY));
            assertTrue(router.capturePointer(34, captured));
            root.removeChild(captured);

            assertTrue(router.move(root, PointerEventData.position(34, 60, 60)).isEmpty());
        }

        assertEquals(List.of("capture:cancel", "pressed:cancel"), events);
        root.close();
        captured.close();
    }

    @Test
    void throwingDragStartListenerRetiresPressWithoutRepeatingDragEvents() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 60, 60));
        root.addChild(target);
        List<UiEventType> events = new ArrayList<>();
        try (UiPointerRouter router = new UiPointerRouter()) {
            target.addEventListener(UiEventType.DRAG_START, false, event -> {
                events.add(event.type());
                throw new IllegalStateException("drag start failure");
            });
            target.addEventListener(UiEventType.DRAG_MOVE, false, event -> events.add(event.type()));
            target.addEventListener(UiEventType.DRAG_END, false, event -> events.add(event.type()));
            target.addEventListener(UiEventType.POINTER_UP, false, event -> events.add(event.type()));
            router.press(root, PointerEventData.button(20, 10, 10, PointerButton.PRIMARY));
            IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> router.move(root, PointerEventData.position(20, 20, 10)));
            assertEquals("drag start failure", failure.getMessage());
            router.move(root, PointerEventData.position(20, 30, 10));
            router.release(root, PointerEventData.button(20, 30, 10, PointerButton.PRIMARY));
        }
        assertEquals(List.of(UiEventType.DRAG_START), events,
            "a failed DRAG_START must retire its press instead of leaving a partial drag lifecycle");
        root.close();
    }

    @Test
    void throwingPointerUpListenerRetiresPressWithoutRepeatingTerminalEvents() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 60, 60));
        root.addChild(target);
        List<UiEventType> events = new ArrayList<>();
        try (UiPointerRouter router = new UiPointerRouter()) {
            target.addEventListener(UiEventType.POINTER_UP, false, event -> {
                events.add(event.type());
                throw new IllegalStateException("pointer up failure");
            });
            target.addEventListener(UiEventType.CLICK, false, event -> events.add(event.type()));
            router.press(root, PointerEventData.button(19, 10, 10, PointerButton.PRIMARY));
            IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> router.release(root, PointerEventData.button(19, 10, 10, PointerButton.PRIMARY)));
            assertEquals("pointer up failure", failure.getMessage());
            router.release(root, PointerEventData.button(19, 10, 10, PointerButton.PRIMARY));
        }
        assertEquals(List.of(UiEventType.POINTER_UP), events,
            "a throwing POINTER_UP listener must not leave a press that emits duplicate terminal events");
        root.close();
    }
    @Test
    void cancellingPointerFromPointerUpDoesNotEmitClickAfterCancellation() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 60, 60));
        root.addChild(target);
        List<UiEventType> events = new ArrayList<>();
        try (UiPointerRouter router = new UiPointerRouter()) {
            target.addEventListener(UiEventType.POINTER_UP, false, event -> {
                events.add(event.type());
                router.cancel(20);
            });
            target.addEventListener(UiEventType.POINTER_CANCEL, false,
                event -> events.add(event.type()));
            target.addEventListener(UiEventType.CLICK, false,
                event -> events.add(event.type()));
            router.press(root, PointerEventData.button(20, 10, 10, PointerButton.PRIMARY));
            router.release(root, PointerEventData.button(20, 10, 10, PointerButton.PRIMARY));
        }
        assertEquals(List.of(UiEventType.POINTER_UP, UiEventType.POINTER_CANCEL), events);
        root.close();
    }

    @Test
    void disablingTargetFromPointerUpSuppressesClick() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 60, 60));
        root.addChild(target);
        int[] clicks = {0};
        List<UiEventType> events = new ArrayList<>();
        try (UiPointerRouter router = new UiPointerRouter()) {
            target.addEventListener(UiEventType.POINTER_UP, false,
                event -> target.setEnabled(false));
            target.addEventListener(UiEventType.POINTER_CANCEL, false,
                event -> events.add(event.type()));
            target.addEventListener(UiEventType.CLICK, false, event -> clicks[0]++);
            router.press(root, PointerEventData.button(21, 10, 10, PointerButton.PRIMARY));
            assertTrue(router.release(root,
                PointerEventData.button(21, 10, 10, PointerButton.PRIMARY)).isEmpty(),
                "release must not return a target invalidated by its POINTER_UP callback");
        }
        assertEquals(0, clicks[0]);
        assertEquals(List.of(UiEventType.POINTER_CANCEL), events);
        root.close();
    }

    @Test
    void pointerExitHandlerCancelsPointerAndPreventsStaleEnter() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement first = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement second = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        root.addChild(first).addChild(second);
        List<String> events = new ArrayList<>();

        try (UiPointerRouter router = new UiPointerRouter()) {
            first.addEventListener(UiEventType.POINTER_EXIT, false, event -> {
                events.add("first:exit");
                router.cancel(40);
            });
            second.addEventListener(UiEventType.POINTER_ENTER, false,
                event -> events.add("second:enter"));

            router.move(root, PointerEventData.position(40, 10, 10));
            assertTrue(router.move(root, PointerEventData.position(40, 60, 10)).isEmpty());
        }

        assertEquals(List.of("first:exit"), events);
        root.close();
    }

    @Test
    void reentrantMoveDuringPointerExitKeepsNestedHoverAsCurrent() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 120, 100))
            .setHitTestEnabled(false);
        UiElement first = new UiElement().setBounds(new Bounds2(0, 0, 30, 40));
        UiElement second = new UiElement().setBounds(new Bounds2(40, 0, 70, 40));
        UiElement third = new UiElement().setBounds(new Bounds2(80, 0, 110, 40));
        root.addChild(first).addChild(second).addChild(third);
        List<String> events = new ArrayList<>();

        try (UiPointerRouter router = new UiPointerRouter()) {
            first.addEventListener(UiEventType.POINTER_EXIT, false, event -> {
                events.add("first:exit");
                router.move(root, PointerEventData.position(41, 90, 10));
            });
            second.addEventListener(UiEventType.POINTER_ENTER, false,
                event -> events.add("second:enter"));
            third.addEventListener(UiEventType.POINTER_ENTER, false,
                event -> events.add("third:enter"));
            third.addEventListener(UiEventType.POINTER_EXIT, false,
                event -> events.add("third:exit"));

            router.move(root, PointerEventData.position(41, 10, 10));
            assertTrue(router.move(root, PointerEventData.position(41, 50, 10)).isEmpty());
            assertSame(third, router.move(root, PointerEventData.position(41, 90, 10)).orElseThrow());
        }

        assertEquals(List.of("first:exit", "third:enter", "third:exit"), events);
        root.close();
    }

    @Test
    void pointerEnterHandlerCancelsPointerWithoutLeavingStaleHover() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 60, 60));
        root.addChild(target);
        List<UiEventType> events = new ArrayList<>();

        try (UiPointerRouter router = new UiPointerRouter()) {
            target.addEventListener(UiEventType.POINTER_ENTER, false, event -> {
                events.add(event.type());
                router.cancel(42);
            });
            target.addEventListener(UiEventType.POINTER_EXIT, false,
                event -> events.add(event.type()));

            assertTrue(router.move(root, PointerEventData.position(42, 10, 10)).isEmpty());
            assertFalse(router.cancel(42));
        }

        assertEquals(List.of(UiEventType.POINTER_ENTER, UiEventType.POINTER_EXIT), events);
        root.close();
    }
    @Test
    void cancellingFromPointerMoveAbortsDragLifecycleForCurrentSample() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 60, 60));
        root.addChild(target);
        List<UiEventType> events = new ArrayList<>();

        try (UiPointerRouter router = new UiPointerRouter()) {
            target.addEventListener(UiEventType.POINTER_MOVE, false, event -> {
                events.add(event.type());
                router.cancel(50);
            });
            target.addEventListener(UiEventType.DRAG_START, false,
                event -> events.add(event.type()));
            target.addEventListener(UiEventType.DRAG_MOVE, false,
                event -> events.add(event.type()));
            target.addEventListener(UiEventType.POINTER_CANCEL, false,
                event -> events.add(event.type()));
            target.addEventListener(UiEventType.POINTER_EXIT, false,
                event -> events.add(event.type()));

            router.press(root, PointerEventData.button(50, 10, 10, PointerButton.PRIMARY));
            router.move(root, PointerEventData.position(50, 30, 10));
        }

        assertEquals(List.of(
            UiEventType.POINTER_MOVE,
            UiEventType.POINTER_EXIT,
            UiEventType.POINTER_CANCEL
        ), events);
        root.close();
    }

    @Test
    void cancellingFromDragStartPreventsDragMoveForStalePress() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 60, 60));
        root.addChild(target);
        List<UiEventType> events = new ArrayList<>();

        try (UiPointerRouter router = new UiPointerRouter()) {
            target.addEventListener(UiEventType.DRAG_START, false, event -> {
                events.add(event.type());
                router.cancel(51);
            });
            target.addEventListener(UiEventType.DRAG_MOVE, false,
                event -> events.add(event.type()));
            target.addEventListener(UiEventType.POINTER_CANCEL, false,
                event -> events.add(event.type()));
            target.addEventListener(UiEventType.POINTER_EXIT, false,
                event -> events.add(event.type()));

            router.press(root, PointerEventData.button(51, 10, 10, PointerButton.PRIMARY));
            router.move(root, PointerEventData.position(51, 30, 10));
        }

        assertEquals(List.of(
            UiEventType.DRAG_START,
            UiEventType.POINTER_EXIT,
            UiEventType.POINTER_CANCEL
        ), events);
        root.close();
    }

    @Test
    void cancellingFromFirstDragMoveStopsRemainingButtonDragDelivery() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 60, 60));
        root.addChild(target);
        List<UiEventType> events = new ArrayList<>();

        try (UiPointerRouter router = new UiPointerRouter()) {
            target.addEventListener(UiEventType.DRAG_MOVE, false, event -> {
                events.add(event.type());
                router.cancel(52);
            });
            target.addEventListener(UiEventType.DRAG_START, false,
                event -> events.add(event.type()));
            target.addEventListener(UiEventType.POINTER_CANCEL, false,
                event -> events.add(event.type()));

            router.press(root, PointerEventData.button(52, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(52, 10, 10, PointerButton.SECONDARY));
            router.move(root, PointerEventData.position(52, 30, 10));
        }

        assertEquals(List.of(
            UiEventType.DRAG_START,
            UiEventType.DRAG_MOVE,
            UiEventType.POINTER_CANCEL,
            UiEventType.POINTER_CANCEL
        ), events);
        root.close();
    }

    @Test
    void reentrantPressFromPreviousPressCancellationSupersedesOuterPress() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 80, 80));
        root.addChild(target);
        List<String> events = new ArrayList<>();

        try (UiPointerRouter router = new UiPointerRouter()) {
            target.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
                events.add("cancel");
                router.cancel(60);
            });
            target.addEventListener(UiEventType.POINTER_DOWN, false, event -> events.add("down"));
            router.press(root, PointerEventData.button(60, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(60, 10, 10, PointerButton.PRIMARY));
        }

        assertEquals(List.of("down", "cancel"), events);
        root.close();
    }

    @Test
    void clickHandlerCanStartNewPressWithoutOuterReleaseRemovingIt() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 80, 80));
        root.addChild(target);
        List<UiEventType> events = new ArrayList<>();

        try (UiPointerRouter router = new UiPointerRouter()) {
            target.addEventListener(UiEventType.CLICK, false, event -> {
                events.add(event.type());
                if (events.stream().filter(type -> type == UiEventType.CLICK).count() == 1) {
                    router.press(root, PointerEventData.button(61, 10, 10, PointerButton.PRIMARY));
                }
            });
            target.addEventListener(UiEventType.POINTER_DOWN, false,
                event -> events.add(event.type()));
            router.press(root, PointerEventData.button(61, 10, 10, PointerButton.PRIMARY));
            router.release(root, PointerEventData.button(61, 10, 10, PointerButton.PRIMARY));
            router.release(root, PointerEventData.button(61, 10, 10, PointerButton.PRIMARY));
        }

        assertEquals(List.of(
            UiEventType.POINTER_DOWN,
            UiEventType.CLICK,
            UiEventType.POINTER_DOWN,
            UiEventType.CLICK
        ), events);
        root.close();
    }

    @Test
    void dragEndHandlerCanStartNewPressWithoutOuterReleaseRemovingIt() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 80, 80));
        root.addChild(target);
        List<UiEventType> events = new ArrayList<>();

        try (UiPointerRouter router = new UiPointerRouter()) {
            target.addEventListener(UiEventType.DRAG_END, false, event -> {
                events.add(event.type());
                if (events.stream().filter(type -> type == UiEventType.DRAG_END).count() == 1) {
                    router.press(root, PointerEventData.button(62, 10, 10, PointerButton.PRIMARY));
                }
            });
            target.addEventListener(UiEventType.POINTER_DOWN, false,
                event -> events.add(event.type()));
            router.press(root, PointerEventData.button(62, 10, 10, PointerButton.PRIMARY));
            router.move(root, PointerEventData.position(62, 30, 10));
            router.release(root, PointerEventData.button(62, 30, 10, PointerButton.PRIMARY));
            router.release(root, PointerEventData.button(62, 30, 10, PointerButton.PRIMARY));
        }

        assertEquals(List.of(
            UiEventType.POINTER_DOWN,
            UiEventType.DRAG_END,
            UiEventType.POINTER_DOWN,
            UiEventType.DRAG_END
        ), events);
        root.close();
    }


    @Test
    void cancelAggregatesHoverPressAndCaptureFailuresInDispatchOrder() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement captured = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        root.addChild(target).addChild(captured);
        List<String> events = new ArrayList<>();
        IllegalStateException exitFailure = new IllegalStateException("exit failure");
        IllegalArgumentException pressFailure = new IllegalArgumentException("press failure");
        UnsupportedOperationException captureFailure =
            new UnsupportedOperationException("capture failure");

        try (UiPointerRouter router = new UiPointerRouter()) {
            target.addEventListener(UiEventType.POINTER_EXIT, false, event -> {
                events.add("exit");
                throw exitFailure;
            });
            target.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
                events.add("press-cancel");
                throw pressFailure;
            });
            captured.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
                events.add("capture-cancel");
                throw captureFailure;
            });

            router.move(root, PointerEventData.position(72, 10, 10));
            router.press(root, PointerEventData.button(72, 10, 10, PointerButton.PRIMARY));
            assertTrue(router.capturePointer(72, captured));

            IllegalStateException failure = assertThrows(
                IllegalStateException.class, () -> router.cancel(72)
            );
            assertSame(exitFailure, failure);
            assertEquals(List.of(pressFailure, captureFailure),
                List.of(failure.getSuppressed()));
            assertEquals(List.of("exit", "press-cancel", "capture-cancel"), events);
            assertFalse(router.cancel(72), "failed cancellation must still retire the pointer state");
        }

        root.close();
    }

    @Test
    void closeDetachesAllPointersAndContinuesAfterListenerFailure() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 80, 80));
        root.addChild(target);
        List<String> events = new ArrayList<>();
        IllegalStateException lowerPointerFailure =
            new IllegalStateException("lower pointer listener failure");
        IllegalArgumentException higherPointerFailure =
            new IllegalArgumentException("higher pointer listener failure");
        UiPointerRouter router = new UiPointerRouter();
        target.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            int pointerId = ((PointerEventData) event.payload()).pointerId();
            events.add("cancel:" + pointerId);
            if (pointerId == 70) throw lowerPointerFailure;
            if (pointerId == 71) throw higherPointerFailure;
        });
        target.addEventListener(UiEventType.POINTER_EXIT, false,
            event -> events.add("exit:" + ((PointerEventData) event.payload()).pointerId()));

        // Insert in reverse order to verify close() uses deterministic pointer ordering.
        router.press(root, PointerEventData.button(71, 10, 10, PointerButton.PRIMARY));
        router.move(root, PointerEventData.position(71, 10, 10));
        router.press(root, PointerEventData.button(70, 10, 10, PointerButton.PRIMARY));
        router.move(root, PointerEventData.position(70, 10, 10));

        IllegalStateException failure = assertThrows(IllegalStateException.class, router::close);
        assertSame(lowerPointerFailure, failure);
        assertEquals(List.of(higherPointerFailure), List.of(failure.getSuppressed()));
        assertEquals(List.of("exit:70", "cancel:70", "exit:71", "cancel:71"), events);
        assertDoesNotThrow(router::close);
        assertThrows(IllegalStateException.class,
            () -> router.move(root, PointerEventData.position(70, 10, 10)));
        root.close();
    }

    @Test
    void closeIsIdempotentWhenInvokedReentrantlyFromCancellationListener() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 80, 80));
        root.addChild(target);
        List<UiEventType> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter();
        target.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add(event.type());
            assertDoesNotThrow(router::close);
        });
        target.addEventListener(UiEventType.POINTER_EXIT, false,
            event -> events.add(event.type()));

        router.press(root, PointerEventData.button(72, 10, 10, PointerButton.PRIMARY));
        router.move(root, PointerEventData.position(72, 10, 10));
        assertDoesNotThrow(router::close);
        assertEquals(List.of(UiEventType.POINTER_EXIT, UiEventType.POINTER_CANCEL), events);
        root.close();
    }

    @Test
    void throwingHoverExitDoesNotPreventPressCancellation() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 80, 80));
        root.addChild(target);
        List<UiEventType> events = new ArrayList<>();
        target.addEventListener(UiEventType.POINTER_EXIT, false, event -> {
            events.add(event.type());
            throw new IllegalStateException("exit failure");
        });
        target.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add(event.type());
            throw new IllegalArgumentException("press cancel failure");
        });

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(74, 10, 10, PointerButton.PRIMARY));
            router.move(root, PointerEventData.position(74, 10, 10));

            IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> router.cancel(74));
            assertEquals("exit failure", failure.getMessage());
            assertEquals(1, failure.getSuppressed().length);
            assertEquals("press cancel failure", failure.getSuppressed()[0].getMessage());
            assertEquals(List.of(UiEventType.POINTER_EXIT, UiEventType.POINTER_CANCEL), events);
            assertFalse(router.cancel(74));
        }

        root.close();
    }

    @Test
    void cancelContinuesAllNotificationsAfterListenerFailure() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 80, 80));
        root.addChild(target);
        List<UiEventType> events = new ArrayList<>();
        try (UiPointerRouter router = new UiPointerRouter()) {
            target.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
                events.add(event.type());
                throw new IllegalStateException("cancel failure");
            });
            target.addEventListener(UiEventType.POINTER_EXIT, false,
                event -> events.add(event.type()));
            router.press(root, PointerEventData.button(73, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(73, 10, 10, PointerButton.SECONDARY));
            router.move(root, PointerEventData.position(73, 10, 10));

            IllegalStateException failure = assertThrows(
                IllegalStateException.class, () -> router.cancel(73));
            assertEquals("cancel failure", failure.getMessage());
            assertEquals(List.of(
                UiEventType.POINTER_EXIT,
                UiEventType.POINTER_CANCEL,
                UiEventType.POINTER_CANCEL
            ), events);
            assertFalse(router.cancel(73));
        }
        root.close();
    }

    @Test
    void cancelAllContinuesAfterFailureAndPreservesReentrantNewPointerState() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 80, 80));
        root.addChild(target);
        List<String> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter();
        boolean[] reentered = {false};
        target.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            int pointerId = ((PointerEventData) event.payload()).pointerId();
            events.add("cancel:" + pointerId);
            if (pointerId == 80 && !reentered[0]) {
                reentered[0] = true;
                router.move(root, PointerEventData.position(80, 10, 10));
                throw new IllegalArgumentException("first pointer failed");
            }
        });
        target.addEventListener(UiEventType.POINTER_EXIT, false, event -> {
            int pointerId = ((PointerEventData) event.payload()).pointerId();
            events.add("exit:" + pointerId);
        });
        target.addEventListener(UiEventType.POINTER_ENTER, false, event -> {
            int pointerId = ((PointerEventData) event.payload()).pointerId();
            events.add("enter:" + pointerId);
        });

        router.press(root, PointerEventData.button(80, 10, 10, PointerButton.PRIMARY));
        router.move(root, PointerEventData.position(80, 10, 10));
        router.press(root, PointerEventData.button(81, 10, 10, PointerButton.PRIMARY));
        router.move(root, PointerEventData.position(81, 10, 10));

        IllegalArgumentException failure = assertThrows(
            IllegalArgumentException.class, router::cancelAll);
        assertEquals("first pointer failed", failure.getMessage());
        assertEquals(2, events.stream().filter(value -> value.startsWith("cancel:")).count());
        assertEquals(2, events.stream().filter(value -> value.startsWith("exit:")).count());
        assertEquals(List.of("enter:80", "enter:81", "exit:80", "cancel:80",
            "enter:80", "exit:81", "cancel:81"), events,
            "old hover must exit before reentrant routing enters the new pointer state");
        assertTrue(reentered[0]);
        assertTrue(router.cancel(80), "reentrant pointer state must survive the outer cancelAll");
        assertFalse(router.cancel(81));
        router.close();
        root.close();
    }


    @Test
    void dragEndFromOnePointerCanCancelAnotherDragOnTheSameElement() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 80, 80));
        root.addChild(target);
        List<String> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter();
        target.addEventListener(UiEventType.DRAG_START, false, event ->
            events.add("drag-start:" + ((PointerEventData) event.payload()).pointerId()));
        target.addEventListener(UiEventType.DRAG_MOVE, false, event ->
            events.add("drag-move:" + ((PointerEventData) event.payload()).pointerId()));
        target.addEventListener(UiEventType.DRAG_END, false, event -> {
            int pointerId = ((PointerEventData) event.payload()).pointerId();
            events.add("drag-end:" + pointerId);
            if (pointerId == 401) {
                assertTrue(router.cancel(402));
            }
        });
        target.addEventListener(UiEventType.POINTER_CANCEL, false, event ->
            events.add("cancel:" + ((PointerEventData) event.payload()).pointerId()));

        router.press(root, PointerEventData.button(401, 10, 10, PointerButton.PRIMARY));
        router.press(root, PointerEventData.button(402, 10, 10, PointerButton.PRIMARY));
        router.move(root, PointerEventData.position(401, 30, 10));
        router.move(root, PointerEventData.position(402, 30, 10));
        assertTrue(events.contains("drag-start:401"));
        assertTrue(events.contains("drag-start:402"));

        router.release(root, PointerEventData.button(401, 30, 10, PointerButton.PRIMARY));

        assertEquals(1, events.stream().filter(value -> value.equals("drag-end:401")).count());
        assertFalse(events.contains("drag-end:402"),
            "cancelling the second pointer must suppress its pending DRAG_END");
        assertTrue(events.contains("cancel:402"));
        assertFalse(router.cancel(402));

        router.close();
        root.close();
    }


    @Test
    void disablingOrDisposingSharedDragTargetCancelsEveryPointerOnItsNextSample() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement disabled = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement disposed = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        root.addChild(disabled).addChild(disposed);
        List<String> events = new ArrayList<>();

        try (UiPointerRouter router = new UiPointerRouter()) {
            disabled.addEventListener(UiEventType.POINTER_CANCEL, false,
                event -> events.add("disabled:" + ((PointerEventData) event.payload()).pointerId()));
            disabled.addEventListener(UiEventType.CLICK, false,
                event -> events.add("disabled-click"));
            disposed.addEventListener(UiEventType.POINTER_CANCEL, false,
                event -> events.add("disposed:" + ((PointerEventData) event.payload()).pointerId()));
            disposed.addEventListener(UiEventType.CLICK, false,
                event -> events.add("disposed-click"));

            router.press(root, PointerEventData.button(411, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(412, 10, 10, PointerButton.PRIMARY));
            router.move(root, PointerEventData.position(411, 20, 10));
            router.move(root, PointerEventData.position(412, 20, 10));
            disabled.setEnabled(false);
            router.move(root, PointerEventData.position(411, 12, 12));
            router.move(root, PointerEventData.position(412, 12, 12));

            router.press(root, PointerEventData.button(413, 60, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(414, 60, 10, PointerButton.PRIMARY));
            router.move(root, PointerEventData.position(413, 70, 10));
            router.move(root, PointerEventData.position(414, 70, 10));
            disposed.close();
            router.move(root, PointerEventData.position(413, 62, 12));
            router.move(root, PointerEventData.position(414, 62, 12));

            assertEquals(List.of("disabled:411", "disabled:412"), events,
                "disposed elements cannot receive callbacks, but their presses must be retired");
            router.release(root, PointerEventData.button(411, 12, 12, PointerButton.PRIMARY));
            router.release(root, PointerEventData.button(412, 12, 12, PointerButton.PRIMARY));
            router.release(root, PointerEventData.button(413, 62, 12, PointerButton.PRIMARY));
            router.release(root, PointerEventData.button(414, 62, 12, PointerButton.PRIMARY));
            assertFalse(events.contains("disabled-click"));
            assertFalse(events.contains("disposed-click"));
        }

        root.close();
    }

    @Test
    void invalidationFinishesEveryButtonCancellationWhenListenersThrow() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement primary = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement secondary = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        root.addChild(primary).addChild(secondary);
        List<PointerButton> cancelled = new ArrayList<>();
        primary.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            cancelled.add(((PointerEventData) event.payload()).button());
            throw new IllegalStateException("primary cancellation failure");
        });
        secondary.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            cancelled.add(((PointerEventData) event.payload()).button());
            throw new IllegalArgumentException("secondary cancellation failure");
        });

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(501, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(501, 60, 10, PointerButton.SECONDARY));
            primary.setEnabled(false);
            secondary.setEnabled(false);

            IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> router.move(root, PointerEventData.position(501, 20, 10)));
            assertEquals("primary cancellation failure", failure.getMessage());
            assertEquals(1, failure.getSuppressed().length);
            assertEquals("secondary cancellation failure",
                failure.getSuppressed()[0].getMessage());
            assertEquals(2, cancelled.size(),
                "one throwing cancellation listener must not prevent other held buttons from retiring");
            assertTrue(cancelled.contains(PointerButton.PRIMARY));
            assertTrue(cancelled.contains(PointerButton.SECONDARY));

            assertTrue(router.move(root, PointerEventData.position(501, 20, 10)).isEmpty(),
                "the pointer must remain usable after all invalid presses have been retired");
        }

        root.close();
    }

    @Test
    void invalidationCancelsDistinctInvalidCaptureAfterPressFailures() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 120, 40))
            .setHitTestEnabled(false);
        UiElement primary = new UiElement().setBounds(new Bounds2(0, 0, 30, 30));
        UiElement secondary = new UiElement().setBounds(new Bounds2(30, 0, 60, 30));
        UiElement capture = new UiElement().setBounds(new Bounds2(60, 0, 90, 30));
        root.addChild(primary).addChild(secondary).addChild(capture);
        List<String> events = new ArrayList<>();
        primary.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("primary");
            throw new IllegalStateException("primary press cancellation failure");
        });
        secondary.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("secondary");
            throw new IllegalArgumentException("secondary press cancellation failure");
        });
        capture.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("capture");
            throw new UnsupportedOperationException("capture cancellation failure");
        });

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(503, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(503, 40, 10, PointerButton.SECONDARY));
            assertTrue(router.capturePointer(503, capture));

            primary.setEnabled(false);
            secondary.setEnabled(false);
            capture.setEnabled(false);

            IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> router.move(root, PointerEventData.position(503, 100, 10)));
            assertEquals("primary press cancellation failure", failure.getMessage());
            assertEquals(2, failure.getSuppressed().length);
            assertEquals("secondary press cancellation failure",
                failure.getSuppressed()[0].getMessage());
            assertEquals("capture cancellation failure",
                failure.getSuppressed()[1].getMessage());
            assertEquals(List.of("primary", "secondary", "capture"), events,
                "an invalid distinct capture must still be cancelled after press listeners fail");

            assertFalse(router.releasePointerCapture(503),
                "the invalid capture must be retired even when its cancellation listener throws");
            assertTrue(router.move(root, PointerEventData.position(503, 100, 10)).isEmpty());
        }

        root.close();
    }

    @Test
    void invalidationRethrowsFailureAfterListenerReplacesPointerState() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement first = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement second = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        root.addChild(first).addChild(second);
        List<String> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter();
        first.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("first-invalidation");
            IllegalStateException retirementFailure = assertThrows(
                IllegalStateException.class, () -> router.cancel(502));
            assertEquals("reentrant cancellation failure", retirementFailure.getMessage());
            router.move(root, PointerEventData.position(502, 20, 10));
            throw new IllegalStateException("reentrant cancellation failure");
        });
        second.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("second-retirement");
            throw new IllegalStateException("reentrant cancellation failure");
        });

        router.press(root, PointerEventData.button(502, 10, 10, PointerButton.PRIMARY));
        router.press(root, PointerEventData.button(502, 60, 10, PointerButton.SECONDARY));
        first.setEnabled(false);
        second.setEnabled(false);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
            () -> router.move(root, PointerEventData.position(502, 20, 10)));
        assertEquals("reentrant cancellation failure", failure.getMessage());
        assertEquals(List.of("first-invalidation", "second-retirement"), events,
            "the already-retired first press must not be cancelled again; the remaining press must retire once");
        assertFalse(router.cancel(502),
            "the reentrant move outside the UI must not retain an otherwise idle pointer state");

        router.close();
        root.close();
    }

    @Test
    void invalidPressCallbackFailurePreservesAnotherButtonsReplacementAndCancelsCapture() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 130, 40))
            .setHitTestEnabled(false);
        UiElement primary = new UiElement().setBounds(new Bounds2(0, 0, 30, 30));
        UiElement invalidSecondary = new UiElement().setBounds(new Bounds2(35, 0, 60, 30));
        UiElement replacement = new UiElement().setBounds(new Bounds2(70, 0, 100, 30));
        UiElement invalidCapture = new UiElement().setBounds(new Bounds2(105, 0, 125, 30));
        root.addChild(primary).addChild(invalidSecondary).addChild(replacement).addChild(invalidCapture);
        List<String> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter();
        IllegalStateException callbackFailure =
            new IllegalStateException("primary invalidation callback failure");
        primary.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("primary-down"));
        primary.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("primary-cancel");
            invalidSecondary.setEnabled(false);
            assertTrue(router.press(root,
                PointerEventData.button(506, 80, 10, PointerButton.SECONDARY)).isPresent(),
                "the callback must replace the later button's invalidated press");
            invalidCapture.setEnabled(false);
            throw callbackFailure;
        });
        invalidSecondary.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("secondary-down"));
        invalidSecondary.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("old-secondary-cancel"));
        replacement.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("replacement-down"));
        replacement.addEventListener(UiEventType.POINTER_UP, false,
            event -> events.add("replacement-up"));
        replacement.addEventListener(UiEventType.CLICK, false,
            event -> events.add("replacement-click"));
        invalidCapture.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("capture-cancel"));

        router.press(root, PointerEventData.button(506, 10, 10, PointerButton.PRIMARY));
        router.press(root, PointerEventData.button(506, 45, 10, PointerButton.SECONDARY));
        assertTrue(router.capturePointer(506, invalidCapture));
        primary.setEnabled(false);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
            () -> router.move(root, PointerEventData.position(506, 20, 10)));
        assertSame(callbackFailure, failure,
            "the original callback failure must propagate after remaining invalidation work");
        assertEquals(List.of("primary-down", "secondary-down", "primary-cancel",
            "old-secondary-cancel", "capture-cancel", "replacement-down"), events);
        assertFalse(router.releasePointerCapture(506),
            "the distinct invalid capture must be retired despite the callback failure");
        assertTrue(router.release(root,
            PointerEventData.button(506, 80, 10, PointerButton.SECONDARY)).isPresent(),
            "the stale outer snapshot must preserve the replacement press");
        assertEquals(List.of("primary-down", "secondary-down", "primary-cancel",
            "old-secondary-cancel", "capture-cancel", "replacement-down",
            "replacement-up", "replacement-click"), events);

        router.close();
        root.close();
    }

    @Test
    void invalidCaptureCallbackCanReplacePointerStateWithoutStaleCleanup() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 120, 40))
            .setHitTestEnabled(false);
        UiElement validPress = new UiElement().setBounds(new Bounds2(0, 0, 40, 30));
        UiElement invalidCapture = new UiElement().setBounds(new Bounds2(60, 0, 100, 30));
        root.addChild(validPress).addChild(invalidCapture);
        List<String> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter();
        validPress.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("valid-down"));
        validPress.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("valid-cancel"));
        invalidCapture.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("capture-cancel");
            assertTrue(router.cancel(504),
                "the invalid capture callback must be able to retire the old pointer state");
            assertTrue(router.press(root,
                PointerEventData.button(504, 10, 10, PointerButton.PRIMARY)).isPresent(),
                "the callback must be able to establish a replacement pointer state");
        });

        router.press(root, PointerEventData.button(504, 10, 10, PointerButton.PRIMARY));
        assertTrue(router.capturePointer(504, invalidCapture));
        invalidCapture.setEnabled(false);

        assertTrue(router.move(root, PointerEventData.position(504, 110, 10)).isEmpty(),
            "the outer move must stop after its pointer state is replaced");
        assertEquals(List.of("valid-down", "capture-cancel", "valid-cancel", "valid-down"), events);
        assertTrue(router.release(root,
            PointerEventData.button(504, 10, 10, PointerButton.PRIMARY)).isPresent(),
            "stale invalidation cleanup must not remove the replacement press");

        router.close();
        root.close();
    }

    @Test
    void invalidCaptureCallbackCanReplacePointerStateAndThenThrow() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 120, 40))
            .setHitTestEnabled(false);
        UiElement validPress = new UiElement().setBounds(new Bounds2(0, 0, 40, 30));
        UiElement invalidCapture = new UiElement().setBounds(new Bounds2(60, 0, 100, 30));
        root.addChild(validPress).addChild(invalidCapture);
        List<String> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter();
        IllegalStateException callbackFailure =
            new IllegalStateException("invalid capture callback failure");
        validPress.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("valid-down"));
        validPress.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("valid-cancel"));
        invalidCapture.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("capture-cancel");
            assertTrue(router.cancel(505),
                "the invalid capture callback must retire the old pointer state");
            assertTrue(router.press(root,
                PointerEventData.button(505, 10, 10, PointerButton.PRIMARY)).isPresent(),
                "the callback must establish a replacement pointer state before failing");
            throw callbackFailure;
        });

        router.press(root, PointerEventData.button(505, 10, 10, PointerButton.PRIMARY));
        assertTrue(router.capturePointer(505, invalidCapture));
        invalidCapture.setEnabled(false);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
            () -> router.move(root, PointerEventData.position(505, 110, 10)));
        assertSame(callbackFailure, failure,
            "the callback failure must propagate unchanged after reentrant state replacement");
        assertEquals(List.of("valid-down", "capture-cancel", "valid-cancel", "valid-down"), events);
        assertTrue(router.release(root,
            PointerEventData.button(505, 10, 10, PointerButton.PRIMARY)).isPresent(),
            "the stale outer invalidation path must preserve the replacement press");

        router.close();
        root.close();
    }

    @Test
    void throwingDragMoveListenerKeepsTheEstablishedDragLifecycleConsistent() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 80, 80));
        root.addChild(target);
        List<UiEventType> events = new ArrayList<>();
        boolean[] fail = {true};
        for (UiEventType type : List.of(UiEventType.DRAG_START, UiEventType.DRAG_MOVE,
            UiEventType.DRAG_END, UiEventType.POINTER_UP)) {
            target.addEventListener(type, false, event -> {
                events.add(event.type());
                if (type == UiEventType.DRAG_MOVE && fail[0]) {
                    fail[0] = false;
                    throw new IllegalStateException("drag move failure");
                }
            });
        }

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(601, 10, 10, PointerButton.PRIMARY));
            IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> router.move(root, PointerEventData.position(601, 30, 10)));
            assertEquals("drag move failure", failure.getMessage());
            router.move(root, PointerEventData.position(601, 32, 10));
            router.release(root, PointerEventData.button(601, 32, 10, PointerButton.PRIMARY));
            router.release(root, PointerEventData.button(601, 32, 10, PointerButton.PRIMARY));
        }

        assertEquals(List.of(UiEventType.DRAG_START, UiEventType.DRAG_MOVE,
            UiEventType.DRAG_MOVE, UiEventType.POINTER_UP, UiEventType.DRAG_END), events);
        root.close();
    }

    @Test
    void throwingDragEndListenerDoesNotRepeatTerminalEvents() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 80, 80));
        root.addChild(target);
        List<UiEventType> events = new ArrayList<>();
        target.addEventListener(UiEventType.POINTER_UP, false,
            event -> events.add(event.type()));
        target.addEventListener(UiEventType.DRAG_START, false,
            event -> events.add(event.type()));
        target.addEventListener(UiEventType.DRAG_END, false, event -> {
            events.add(event.type());
            throw new IllegalStateException("drag end failure");
        });

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(602, 10, 10, PointerButton.PRIMARY));
            router.move(root, PointerEventData.position(602, 30, 10));
            IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> router.release(root, PointerEventData.button(602, 30, 10, PointerButton.PRIMARY)));
            assertEquals("drag end failure", failure.getMessage());
            router.release(root, PointerEventData.button(602, 30, 10, PointerButton.PRIMARY));
        }

        assertEquals(List.of(UiEventType.DRAG_START, UiEventType.POINTER_UP, UiEventType.DRAG_END),
            events);
        root.close();
    }

    @Test
    void successfulFocusCallbackReplacementKeepsItsCaptureAndSkipsStaleDown() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 140, 50))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 40, 40))
            .setFocusable(true);
        UiElement capture = new UiElement().setBounds(new Bounds2(90, 0, 125, 40));
        root.addChild(target).addChild(capture);
        List<String> events = new ArrayList<>();
        UiPointerRouter[] holder = new UiPointerRouter[1];
        boolean[] reentered = {false};
        UiPointerRouter router = new UiPointerRouter(new UiHitTester(),
            new dev.chunkover.lanthanum.core.ui.event.UiEventDispatcher(), 4.0, element -> {
                if (!reentered[0]) {
                    reentered[0] = true;
                    holder[0].press(root,
                        PointerEventData.button(739, 10, 10, PointerButton.PRIMARY));
                    assertTrue(holder[0].capturePointer(739, capture));
                }
            });
        holder[0] = router;
        target.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("target-down"));
        target.addEventListener(UiEventType.CLICK, false,
            event -> events.add("target-click"));
        capture.addEventListener(UiEventType.POINTER_UP, false,
            event -> events.add("capture-up"));

        router.press(root, PointerEventData.button(739, 10, 10, PointerButton.PRIMARY));
        assertEquals(List.of("target-down"), events,
            "only the reentrant replacement press may receive POINTER_DOWN");
        assertTrue(router.releasePointerCapture(739),
            "the capture installed by the replacement press must survive the stale outer focus callback");
        assertTrue(router.capturePointer(739, capture));
        router.release(root, PointerEventData.button(739, 10, 10, PointerButton.PRIMARY));

        assertEquals(List.of("target-down", "capture-up", "target-click"), events);
        router.close();
        root.close();
    }

    @Test
    void successfulFocusCallbackInvalidatingAnotherHeldPressAndCaptureCancelsBoth() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 150, 50))
            .setHitTestEnabled(false);
        UiElement secondary = new UiElement().setBounds(new Bounds2(0, 0, 40, 40))
            .setFocusable(true);
        UiElement primary = new UiElement().setBounds(new Bounds2(50, 0, 90, 40))
            .setFocusable(true);
        UiElement capture = new UiElement().setBounds(new Bounds2(100, 0, 140, 40));
        root.addChild(secondary).addChild(primary).addChild(capture);
        List<String> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter(new UiHitTester(),
            new dev.chunkover.lanthanum.core.ui.event.UiEventDispatcher(), 4.0, element -> {
                if (element == primary) {
                    root.removeChild(secondary);
                    root.removeChild(capture);
                }
            });
        secondary.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("secondary-down"));
        secondary.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("secondary-cancel"));
        capture.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("capture-cancel"));
        primary.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("primary-down"));

        router.press(root, PointerEventData.button(742, 10, 10, PointerButton.SECONDARY));
        assertTrue(router.capturePointer(742, capture));
        router.press(root, PointerEventData.button(742, 60, 10, PointerButton.PRIMARY));

        assertEquals(List.of("secondary-down", "secondary-cancel",
            "capture-cancel", "primary-down"), events,
            "focus-time tree mutations must cancel invalid secondary state before outer DOWN");
        router.close();
        root.close();
        secondary.close();
        capture.close();
    }

    @Test
    void throwingFocusCallbackStillCancelsOtherInvalidPressAndCapture() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 150, 50))
            .setHitTestEnabled(false);
        UiElement secondary = new UiElement().setBounds(new Bounds2(0, 0, 40, 40))
            .setFocusable(true);
        UiElement primary = new UiElement().setBounds(new Bounds2(50, 0, 90, 40))
            .setFocusable(true);
        UiElement capture = new UiElement().setBounds(new Bounds2(100, 0, 140, 40));
        root.addChild(secondary).addChild(primary).addChild(capture);
        List<String> events = new ArrayList<>();
        IllegalStateException focusFailure = new IllegalStateException("primary focus failed");
        IllegalArgumentException cancellationFailure =
            new IllegalArgumentException("secondary cancellation failed");
        UiPointerRouter router = new UiPointerRouter(new UiHitTester(),
            new dev.chunkover.lanthanum.core.ui.event.UiEventDispatcher(), 4.0, element -> {
                if (element == primary) {
                    root.removeChild(secondary);
                    root.removeChild(capture);
                    throw focusFailure;
                }
            });
        secondary.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("secondary-down"));
        secondary.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("secondary-cancel");
            throw cancellationFailure;
        });
        capture.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("capture-cancel"));
        primary.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("primary-down"));

        router.press(root, PointerEventData.button(743, 10, 10, PointerButton.SECONDARY));
        assertTrue(router.capturePointer(743, capture));
        IllegalStateException failure = assertThrows(IllegalStateException.class,
            () -> router.press(root, PointerEventData.button(743, 60, 10, PointerButton.PRIMARY)));

        assertSame(focusFailure, failure);
        assertEquals(1, failure.getSuppressed().length);
        assertSame(cancellationFailure, failure.getSuppressed()[0]);
        assertEquals(List.of("secondary-down", "secondary-cancel", "capture-cancel"), events,
            "the failed focus operation must reconcile other invalid state and preserve its primary failure");
        router.close();
        root.close();
        secondary.close();
        capture.close();
    }

    @Test
    void focusCallbackReplacingThenInvalidatingAnotherButtonsPressCancelsReplacementOnly() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 200, 50))
            .setHitTestEnabled(false);
        UiElement original = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement replacement = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        UiElement primary = new UiElement().setBounds(new Bounds2(100, 0, 140, 40))
            .setFocusable(true);
        UiElement capture = new UiElement().setBounds(new Bounds2(150, 0, 190, 40));
        root.addChild(original).addChild(replacement).addChild(primary).addChild(capture);
        List<String> events = new ArrayList<>();
        UiPointerRouter[] holder = new UiPointerRouter[1];
        boolean[] reentered = {false};
        UiPointerRouter router = new UiPointerRouter(new UiHitTester(),
            new dev.chunkover.lanthanum.core.ui.event.UiEventDispatcher(), 4.0, element -> {
                if (element == primary && !reentered[0]) {
                    reentered[0] = true;
                    holder[0].press(root,
                        PointerEventData.button(744, 60, 10, PointerButton.SECONDARY));
                    assertTrue(holder[0].capturePointer(744, capture));
                    root.removeChild(replacement);
                    root.removeChild(capture);
                }
            });
        holder[0] = router;
        original.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("original-down"));
        original.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("original-cancel"));
        replacement.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("replacement-down"));
        replacement.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("replacement-cancel"));
        capture.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("capture-cancel"));
        primary.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("primary-down"));

        router.press(root, PointerEventData.button(744, 10, 10, PointerButton.SECONDARY));
        router.press(root, PointerEventData.button(744, 110, 10, PointerButton.PRIMARY));

        assertEquals(List.of("original-down", "original-cancel", "replacement-down",
            "replacement-cancel", "capture-cancel", "primary-down"), events,
            "the stale original press must be retired, then the invalid replacement and capture, while primary survives");
        router.close();
        root.close();
        original.close();
        replacement.close();
        capture.close();
    }

    @Test
    void throwingFocusCallbackReplacingThenInvalidatingAnotherButtonsPressReconcilesReplacement() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 200, 50))
            .setHitTestEnabled(false);
        UiElement original = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement replacement = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        UiElement primary = new UiElement().setBounds(new Bounds2(100, 0, 140, 40))
            .setFocusable(true);
        UiElement capture = new UiElement().setBounds(new Bounds2(150, 0, 190, 40));
        root.addChild(original).addChild(replacement).addChild(primary).addChild(capture);
        List<String> events = new ArrayList<>();
        UiPointerRouter[] holder = new UiPointerRouter[1];
        boolean[] reentered = {false};
        IllegalStateException focusFailure = new IllegalStateException("primary focus failed");
        UiPointerRouter router = new UiPointerRouter(new UiHitTester(),
            new dev.chunkover.lanthanum.core.ui.event.UiEventDispatcher(), 4.0, element -> {
                if (element == primary && !reentered[0]) {
                    reentered[0] = true;
                    holder[0].press(root,
                        PointerEventData.button(745, 60, 10, PointerButton.SECONDARY));
                    assertTrue(holder[0].capturePointer(745, capture));
                    root.removeChild(replacement);
                    root.removeChild(capture);
                    throw focusFailure;
                }
            });
        holder[0] = router;
        original.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("original-down"));
        original.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("original-cancel"));
        replacement.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("replacement-down"));
        replacement.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("replacement-cancel"));
        capture.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("capture-cancel"));

        router.press(root, PointerEventData.button(745, 10, 10, PointerButton.SECONDARY));
        IllegalStateException failure = assertThrows(IllegalStateException.class,
            () -> router.press(root, PointerEventData.button(745, 110, 10, PointerButton.PRIMARY)));

        assertSame(focusFailure, failure);
        assertEquals(List.of("original-down", "original-cancel", "replacement-down",
            "replacement-cancel", "capture-cancel"), events,
            "the original focus failure must propagate after the replacement lifecycle is reconciled");
        router.close();
        root.close();
        original.close();
        replacement.close();
        capture.close();
    }

    @Test
    void throwingInvalidationCallbackPreservesItsReentrantReplacementButRetiresOuterPress() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 200, 50))
            .setHitTestEnabled(false);
        UiElement original = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement replacement = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        UiElement primary = new UiElement().setBounds(new Bounds2(100, 0, 140, 40))
            .setFocusable(true);
        UiElement capture = new UiElement().setBounds(new Bounds2(150, 0, 190, 40));
        root.addChild(original).addChild(replacement).addChild(primary).addChild(capture);
        List<String> events = new ArrayList<>();
        UiPointerRouter[] holder = new UiPointerRouter[1];
        IllegalStateException cancellationFailure =
            new IllegalStateException("secondary cancellation failed");
        boolean[] reentered = {false};
        UiPointerRouter router = new UiPointerRouter(new UiHitTester(),
            new dev.chunkover.lanthanum.core.ui.event.UiEventDispatcher(), 4.0, element -> {
                if (element == primary) root.removeChild(original);
            });
        holder[0] = router;
        original.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("original-down"));
        original.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("original-cancel");
            if (!reentered[0]) {
                reentered[0] = true;
                holder[0].press(root,
                    PointerEventData.button(746, 60, 10, PointerButton.SECONDARY));
                assertTrue(holder[0].capturePointer(746, capture));
                throw cancellationFailure;
            }
        });
        replacement.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("replacement-down"));
        replacement.addEventListener(UiEventType.CLICK, false,
            event -> events.add("replacement-click"));
        capture.addEventListener(UiEventType.POINTER_UP, false,
            event -> events.add("capture-up"));
        primary.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("primary-down"));

        router.press(root, PointerEventData.button(746, 10, 10, PointerButton.SECONDARY));
        IllegalStateException failure = assertThrows(IllegalStateException.class,
            () -> router.press(root, PointerEventData.button(746, 110, 10, PointerButton.PRIMARY)));

        assertSame(cancellationFailure, failure);
        assertEquals(List.of("original-down", "original-cancel", "replacement-down"), events,
            "the failed invalidation must not publish outer DOWN or discard the reentrant replacement");
        assertTrue(router.releasePointerCapture(746),
            "the capture acquired by the cancellation callback must survive outer cleanup");
        assertTrue(router.capturePointer(746, capture));
        router.release(root, PointerEventData.button(746, 60, 10, PointerButton.SECONDARY));
        assertEquals(List.of("original-down", "original-cancel", "replacement-down",
            "capture-up", "replacement-click"), events);

        router.close();
        root.close();
        original.close();
        capture.close();
    }

    @Test
    void invalidPressCancellationCallbackCanReplacePressAndCaptureWithoutOuterCleanup() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 200, 50))
            .setHitTestEnabled(false);
        UiElement original = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement replacement = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        UiElement primary = new UiElement().setBounds(new Bounds2(100, 0, 140, 40))
            .setFocusable(true);
        UiElement capture = new UiElement().setBounds(new Bounds2(150, 0, 190, 40));
        root.addChild(original).addChild(replacement).addChild(primary).addChild(capture);
        List<String> events = new ArrayList<>();
        UiPointerRouter[] holder = new UiPointerRouter[1];
        boolean[] reentered = {false};
        UiPointerRouter router = new UiPointerRouter(new UiHitTester(),
            new dev.chunkover.lanthanum.core.ui.event.UiEventDispatcher(), 4.0, element -> {
                if (element == primary) root.removeChild(original);
            });
        holder[0] = router;
        original.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("original-down"));
        original.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("original-cancel");
            if (!reentered[0]) {
                reentered[0] = true;
                holder[0].press(root,
                    PointerEventData.button(747, 60, 10, PointerButton.SECONDARY));
                assertTrue(holder[0].capturePointer(747, capture));
            }
        });
        replacement.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("replacement-down"));
        replacement.addEventListener(UiEventType.CLICK, false,
            event -> events.add("replacement-click"));
        capture.addEventListener(UiEventType.POINTER_UP, false,
            event -> events.add("capture-up"));
        primary.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("primary-down"));
        primary.addEventListener(UiEventType.CLICK, false,
            event -> events.add("primary-click"));

        router.press(root, PointerEventData.button(747, 10, 10, PointerButton.SECONDARY));
        router.press(root, PointerEventData.button(747, 110, 10, PointerButton.PRIMARY));

        assertEquals(List.of("original-down", "original-cancel", "replacement-down",
            "primary-down"), events);
        router.release(root, PointerEventData.button(747, 60, 10, PointerButton.SECONDARY));
        router.release(root, PointerEventData.button(747, 110, 10, PointerButton.PRIMARY));
        assertEquals(List.of("original-down", "original-cancel", "replacement-down",
            "primary-down", "capture-up", "replacement-click", "capture-up", "primary-click"),
            events, "reentrant replacement and pointer-wide capture must both remain live");

        router.close();
        root.close();
        original.close();
        capture.close();
    }

    @Test
    void invalidationCallbackCreatedInvalidPressIsReconciledInSamePass() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 200, 50))
            .setHitTestEnabled(false);
        UiElement original = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement replacement = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        UiElement primary = new UiElement().setBounds(new Bounds2(100, 0, 140, 40))
            .setFocusable(true);
        UiElement capture = new UiElement().setBounds(new Bounds2(150, 0, 190, 40));
        root.addChild(original).addChild(replacement).addChild(primary).addChild(capture);
        List<String> events = new ArrayList<>();
        UiPointerRouter[] holder = new UiPointerRouter[1];
        boolean[] reentered = {false};
        UiPointerRouter router = new UiPointerRouter(new UiHitTester(),
            new dev.chunkover.lanthanum.core.ui.event.UiEventDispatcher(), 4.0, element -> {
                if (element == primary) root.removeChild(original);
            });
        holder[0] = router;
        original.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("original-down"));
        original.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("original-cancel");
            if (!reentered[0]) {
                reentered[0] = true;
                holder[0].press(root,
                    PointerEventData.button(748, 60, 10, PointerButton.MIDDLE));
                assertTrue(holder[0].capturePointer(748, capture));
                root.removeChild(replacement);
                root.removeChild(capture);
            }
        });
        replacement.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("replacement-down"));
        replacement.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("replacement-cancel"));
        capture.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("capture-cancel"));
        primary.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("primary-down"));

        router.press(root, PointerEventData.button(748, 10, 10, PointerButton.SECONDARY));
        router.press(root, PointerEventData.button(748, 110, 10, PointerButton.PRIMARY));

        assertEquals(List.of("original-down", "original-cancel", "replacement-down",
            "replacement-cancel", "capture-cancel", "primary-down"), events,
            "the outer reconciliation must cancel invalid reentrant presses and capture");

        router.close();
        root.close();
    }

    @Test
    void capturePointerRejectsWhenSameButtonInvalidReplacementWasDeferred() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 200, 50))
            .setHitTestEnabled(false);
        UiElement original = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement replacement = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        UiElement capture = new UiElement().setBounds(new Bounds2(100, 0, 140, 40));
        root.addChild(original).addChild(replacement).addChild(capture);
        List<String> events = new ArrayList<>();
        UiPointerRouter[] holder = new UiPointerRouter[1];
        boolean[] reentered = {false};
        UiPointerRouter router = new UiPointerRouter();
        holder[0] = router;
        original.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("original-down"));
        original.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("original-cancel");
            if (!reentered[0]) {
                reentered[0] = true;
                holder[0].press(root,
                    PointerEventData.button(750, 60, 10, PointerButton.PRIMARY));
                root.removeChild(replacement);
            }
        });
        replacement.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("replacement-down"));
        replacement.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("replacement-cancel"));
        replacement.addEventListener(UiEventType.POINTER_UP, false,
            event -> events.add("replacement-up"));
        replacement.addEventListener(UiEventType.CLICK, false,
            event -> events.add("replacement-click"));
        router.press(root, PointerEventData.button(750, 10, 10, PointerButton.PRIMARY));
        root.removeChild(original);

        assertFalse(router.capturePointer(750, capture),
            "capture must not be installed while a deferred same-button replacement is invalid");
        router.release(root, PointerEventData.button(750, 60, 10, PointerButton.PRIMARY));
        assertEquals(List.of("original-down", "original-cancel", "replacement-down",
            "replacement-cancel"), events,
            "the next release must cancel the invalid replacement without UP or CLICK");

        router.close();
        root.close();
    }

    @Test
    void sameButtonInvalidReplacementIsReconciledBeforeNextReleaseDelivery() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 200, 50))
            .setHitTestEnabled(false);
        UiElement original = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement replacement = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        UiElement secondary = new UiElement().setBounds(new Bounds2(100, 0, 140, 40));
        root.addChild(original).addChild(replacement).addChild(secondary);
        List<String> events = new ArrayList<>();
        UiPointerRouter[] holder = new UiPointerRouter[1];
        boolean[] reentered = {false};
        UiPointerRouter router = new UiPointerRouter();
        holder[0] = router;
        original.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("original-down"));
        original.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("original-cancel");
            if (!reentered[0]) {
                reentered[0] = true;
                holder[0].press(root,
                    PointerEventData.button(749, 60, 10, PointerButton.PRIMARY));
                root.removeChild(replacement);
            }
        });
        replacement.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("replacement-down"));
        replacement.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("replacement-cancel"));
        replacement.addEventListener(UiEventType.POINTER_UP, false,
            event -> events.add("replacement-up"));
        replacement.addEventListener(UiEventType.CLICK, false,
            event -> events.add("replacement-click"));
        secondary.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("secondary-down"));

        router.press(root, PointerEventData.button(749, 10, 10, PointerButton.PRIMARY));
        root.removeChild(original);
        router.press(root, PointerEventData.button(749, 110, 10, PointerButton.SECONDARY));

        assertEquals(List.of("original-down", "original-cancel", "replacement-down",
            "replacement-cancel", "secondary-down"), events,
            "the outer press must reconcile a reentrant replacement before dispatching its own DOWN");
        router.release(root, PointerEventData.button(749, 60, 10, PointerButton.PRIMARY));
        assertEquals(List.of("original-down", "original-cancel", "replacement-down",
            "replacement-cancel", "secondary-down"), events,
            "the invalid replacement must not receive UP or CLICK on a later release");

        router.close();
        root.close();
    }

    @Test
    void focusCallbackCanPressAnotherButtonWithoutSupersedingOuterPress() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 150, 50))
            .setHitTestEnabled(false);
        UiElement primary = new UiElement().setBounds(new Bounds2(0, 0, 40, 40))
            .setFocusable(true);
        UiElement secondary = new UiElement().setBounds(new Bounds2(50, 0, 90, 40))
            .setFocusable(true);
        UiElement capture = new UiElement().setBounds(new Bounds2(100, 0, 140, 40));
        root.addChild(primary).addChild(secondary).addChild(capture);
        List<String> events = new ArrayList<>();
        UiPointerRouter[] holder = new UiPointerRouter[1];
        boolean[] reentered = {false};
        UiPointerRouter router = new UiPointerRouter(new UiHitTester(),
            new dev.chunkover.lanthanum.core.ui.event.UiEventDispatcher(), 4.0, element -> {
                if (element == primary && !reentered[0]) {
                    reentered[0] = true;
                    holder[0].press(root,
                        PointerEventData.button(740, 60, 10, PointerButton.SECONDARY));
                    assertTrue(holder[0].capturePointer(740, capture));
                }
            });
        holder[0] = router;
        primary.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("primary-down"));
        secondary.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("secondary-down"));
        secondary.addEventListener(UiEventType.CLICK, false,
            event -> events.add("secondary-click"));
        capture.addEventListener(UiEventType.POINTER_UP, false,
            event -> events.add("capture-up"));

        router.press(root, PointerEventData.button(740, 10, 10, PointerButton.PRIMARY));
        assertEquals(List.of("secondary-down", "primary-down"), events);
        assertTrue(router.releasePointerCapture(740));
        assertTrue(router.capturePointer(740, capture));
        router.release(root, PointerEventData.button(740, 60, 10, PointerButton.SECONDARY));
        assertEquals(List.of("secondary-down", "primary-down", "capture-up", "secondary-click"),
            events);

        router.close();
        root.close();
    }

    @Test
    void throwingFocusCallbackPreservesAnotherButtonsPressAndCapture() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 150, 50))
            .setHitTestEnabled(false);
        UiElement primary = new UiElement().setBounds(new Bounds2(0, 0, 40, 40))
            .setFocusable(true);
        UiElement secondary = new UiElement().setBounds(new Bounds2(50, 0, 90, 40))
            .setFocusable(true);
        UiElement capture = new UiElement().setBounds(new Bounds2(100, 0, 140, 40));
        root.addChild(primary).addChild(secondary).addChild(capture);
        List<String> events = new ArrayList<>();
        UiPointerRouter[] holder = new UiPointerRouter[1];
        boolean[] reentered = {false};
        IllegalStateException failure = new IllegalStateException("primary focus failed");
        UiPointerRouter router = new UiPointerRouter(new UiHitTester(),
            new dev.chunkover.lanthanum.core.ui.event.UiEventDispatcher(), 4.0, element -> {
                if (element == primary && !reentered[0]) {
                    reentered[0] = true;
                    holder[0].press(root,
                        PointerEventData.button(741, 60, 10, PointerButton.SECONDARY));
                    assertTrue(holder[0].capturePointer(741, capture));
                    throw failure;
                }
            });
        holder[0] = router;
        primary.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("primary-down"));
        secondary.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("secondary-down"));
        secondary.addEventListener(UiEventType.CLICK, false,
            event -> events.add("secondary-click"));
        capture.addEventListener(UiEventType.POINTER_UP, false,
            event -> events.add("capture-up"));

        assertSame(failure, assertThrows(IllegalStateException.class,
            () -> router.press(root,
                PointerEventData.button(741, 10, 10, PointerButton.PRIMARY))));
        assertEquals(List.of("secondary-down"), events);

        router.release(root, PointerEventData.button(741, 60, 10, PointerButton.SECONDARY));
        assertEquals(List.of("secondary-down", "capture-up", "secondary-click"), events);

        router.close();
        root.close();
    }

    @Test
    void throwingPressFocusHandlerRetiresOnlyTheOriginalPress() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 80, 80))
            .setFocusable(true);
        root.addChild(target);
        List<UiEventType> events = new ArrayList<>();
        target.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add(event.type()));
        target.addEventListener(UiEventType.POINTER_UP, false,
            event -> events.add(event.type()));
        UiPointerRouter[] holder = new UiPointerRouter[1];
        boolean[] reentered = {false};
        UiPointerRouter router = new UiPointerRouter(new UiHitTester(),
            new dev.chunkover.lanthanum.core.ui.event.UiEventDispatcher(), 4.0, element -> {
                if (!reentered[0]) {
                    reentered[0] = true;
                    holder[0].press(root, PointerEventData.button(603, 10, 10, PointerButton.PRIMARY));
                    throw new IllegalStateException("focus failure");
                }
            });
        holder[0] = router;

        IllegalStateException failure = assertThrows(IllegalStateException.class,
            () -> router.press(root, PointerEventData.button(603, 10, 10, PointerButton.PRIMARY)));
        assertEquals("focus failure", failure.getMessage());
        assertEquals(List.of(UiEventType.POINTER_DOWN), events);
        router.release(root, PointerEventData.button(603, 10, 10, PointerButton.PRIMARY));
        assertEquals(List.of(UiEventType.POINTER_DOWN, UiEventType.POINTER_UP), events);
        router.close();
        root.close();
    }


    @Test
    void invalidationCallbackCanReplaceAnotherPressAndCaptureBeforeInvalidatingOldCapture() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement invalidPress = new UiElement().setBounds(new Bounds2(0, 0, 20, 20));
        UiElement oldSecondary = new UiElement().setBounds(new Bounds2(20, 0, 40, 20));
        UiElement replacementPress = new UiElement().setBounds(new Bounds2(40, 0, 60, 20));
        UiElement oldCapture = new UiElement().setBounds(new Bounds2(60, 0, 80, 20));
        UiElement replacementCapture = new UiElement().setBounds(new Bounds2(80, 0, 100, 20));
        UiElement heldMiddle = new UiElement().setBounds(new Bounds2(0, 30, 20, 50));
        root.addChild(invalidPress).addChild(oldSecondary).addChild(replacementPress)
            .addChild(oldCapture).addChild(replacementCapture).addChild(heldMiddle);
        List<String> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter();
        IllegalStateException callbackFailure =
            new IllegalStateException("invalidation callback failure");

        invalidPress.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("invalid-primary-cancel");
            // Keep a third button held so replacing SECONDARY does not retire
            // the pointer-wide capture as a side effect of the nested press.
            router.press(root, PointerEventData.button(605, 50, 10, PointerButton.SECONDARY));
            assertTrue(router.capturePointer(605, replacementCapture));
            oldCapture.setEnabled(false);
            throw callbackFailure;
        });
        oldSecondary.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("old-secondary-cancel"));
        oldCapture.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("old-capture-cancel"));
        replacementCapture.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> events.add("replacement-capture-move"));
        replacementCapture.addEventListener(UiEventType.POINTER_UP, false,
            event -> events.add("replacement-capture-up"));
        replacementPress.addEventListener(UiEventType.CLICK, false,
            event -> events.add("replacement-click"));

        router.press(root, PointerEventData.button(605, 10, 10, PointerButton.PRIMARY));
        router.press(root, PointerEventData.button(605, 30, 10, PointerButton.SECONDARY));
        router.press(root, PointerEventData.button(605, 10, 40, PointerButton.MIDDLE));
        assertTrue(router.capturePointer(605, oldCapture));
        invalidPress.setEnabled(false);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
            () -> router.move(root, PointerEventData.position(605, 90, 90)));
        assertSame(callbackFailure, failure);
        assertEquals(List.of("invalid-primary-cancel", "old-secondary-cancel"), events,
            "the stale outer snapshot must neither retire the replacement Press nor cancel the old capture");

        router.move(root, PointerEventData.position(605, 51, 10));
        router.release(root, PointerEventData.button(605, 50, 10, PointerButton.SECONDARY));
        router.release(root, PointerEventData.button(605, 10, 40, PointerButton.MIDDLE));

        assertEquals(List.of("invalid-primary-cancel", "old-secondary-cancel",
            "replacement-capture-move", "replacement-capture-up", "replacement-click",
            "replacement-capture-up"), events);
        router.close();
        root.close();
    }


    @Test
    void invalidationCallbackThatInvalidatesReplacementCaptureCancelsTheLiveCapture() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement invalidPrimary = new UiElement().setBounds(new Bounds2(0, 0, 20, 20));
        UiElement oldSecondary = new UiElement().setBounds(new Bounds2(20, 0, 40, 20));
        UiElement replacementPress = new UiElement().setBounds(new Bounds2(40, 0, 60, 20));
        UiElement oldCapture = new UiElement().setBounds(new Bounds2(60, 0, 80, 20));
        UiElement replacementCapture = new UiElement().setBounds(new Bounds2(80, 0, 100, 20));
        UiElement heldMiddle = new UiElement().setBounds(new Bounds2(0, 30, 20, 50));
        root.addChild(invalidPrimary).addChild(oldSecondary).addChild(replacementPress)
            .addChild(oldCapture).addChild(replacementCapture).addChild(heldMiddle);
        List<String> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter();

        invalidPrimary.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("invalid-primary-cancel");
            router.press(root, PointerEventData.button(606, 50, 10, PointerButton.SECONDARY));
            assertTrue(router.capturePointer(606, replacementCapture));
            // The replacement is valid when installed, but becomes invalid
            // before the outer invalidation pass resumes.
            replacementCapture.setEnabled(false);
        });
        oldSecondary.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("old-secondary-cancel"));
        oldCapture.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("old-capture-cancel"));
        replacementCapture.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("replacement-capture-cancel"));
        replacementPress.addEventListener(UiEventType.POINTER_UP, false,
            event -> events.add("replacement-up"));
        replacementPress.addEventListener(UiEventType.CLICK, false,
            event -> events.add("replacement-click"));

        router.press(root, PointerEventData.button(606, 10, 10, PointerButton.PRIMARY));
        router.press(root, PointerEventData.button(606, 30, 10, PointerButton.SECONDARY));
        router.press(root, PointerEventData.button(606, 10, 40, PointerButton.MIDDLE));
        assertTrue(router.capturePointer(606, oldCapture));
        invalidPrimary.setEnabled(false);

        router.move(root, PointerEventData.position(606, 50, 10));
        router.move(root, PointerEventData.position(606, 50, 10));
        router.release(root, PointerEventData.button(606, 50, 10, PointerButton.SECONDARY));
        router.release(root, PointerEventData.button(606, 10, 40, PointerButton.MIDDLE));

        assertEquals(List.of("invalid-primary-cancel", "old-secondary-cancel",
            "replacement-capture-cancel", "replacement-up", "replacement-click"), events);
        router.close();
        root.close();
    }


    @Test
    void invalidationCallbackCanReplaceCaptureWithoutOuterPassClearingIt() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement invalidPress = new UiElement().setBounds(new Bounds2(0, 0, 20, 20));
        UiElement validPress = new UiElement().setBounds(new Bounds2(20, 0, 40, 20));
        UiElement invalidCapture = new UiElement().setBounds(new Bounds2(40, 0, 60, 20));
        UiElement replacementCapture = new UiElement().setBounds(new Bounds2(60, 0, 80, 20));
        root.addChild(invalidPress).addChild(validPress)
            .addChild(invalidCapture).addChild(replacementCapture);
        List<String> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter();
        invalidPress.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("invalid-press-cancel");
            assertTrue(router.capturePointer(604, replacementCapture));
        });
        invalidCapture.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("old-capture-cancel"));
        replacementCapture.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> events.add("replacement-capture-move"));

        router.press(root, PointerEventData.button(604, 10, 10, PointerButton.PRIMARY));
        router.press(root, PointerEventData.button(604, 30, 10, PointerButton.SECONDARY));
        assertTrue(router.capturePointer(604, invalidCapture));
        invalidPress.setEnabled(false);
        invalidCapture.setEnabled(false);

        router.move(root, PointerEventData.position(604, 90, 90));

        assertEquals(List.of("invalid-press-cancel", "old-capture-cancel",
            "replacement-capture-move"), events);
        router.close();
        root.close();
    }

    @Test
    void pointerCancelCallbackCanReplaceSameButtonWithoutOuterPressOverwritingIt() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement first = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement second = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        root.addChild(first).addChild(second);
        List<String> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter();
        boolean[] reentered = {false};
        first.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("first-cancel");
            if (!reentered[0]) {
                reentered[0] = true;
                router.press(root, PointerEventData.button(700, 10, 10, PointerButton.PRIMARY));
            }
        });
        first.addEventListener(UiEventType.POINTER_DOWN, false, event -> events.add("first-down"));
        first.addEventListener(UiEventType.CLICK, false, event -> events.add("first-click"));
        second.addEventListener(UiEventType.POINTER_DOWN, false, event -> events.add("second-down"));

        router.press(root, PointerEventData.button(700, 10, 10, PointerButton.PRIMARY));
        router.press(root, PointerEventData.button(700, 60, 10, PointerButton.PRIMARY));
        router.release(root, PointerEventData.button(700, 10, 10, PointerButton.PRIMARY));

        assertEquals(List.of("first-down", "first-cancel", "first-down", "first-click"), events);
        router.close();
        root.close();
    }

    @Test
    void throwingSupersededPressCancellationStillNotifiesDistinctCapture() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement pressed = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement captured = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        root.addChild(pressed).addChild(captured);
        List<String> events = new ArrayList<>();
        pressed.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("press-cancel");
            throw new IllegalStateException("press cancellation failure");
        });
        captured.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("capture-cancel");
            throw new IllegalArgumentException("capture cancellation failure");
        });

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(699, 10, 10, PointerButton.PRIMARY));
            assertTrue(router.capturePointer(699, captured));

            IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> router.press(root, PointerEventData.button(699, 10, 10, PointerButton.PRIMARY)));
            assertEquals("press cancellation failure", failure.getMessage());
            assertEquals(1, failure.getSuppressed().length);
            assertEquals("capture cancellation failure", failure.getSuppressed()[0].getMessage());
            assertEquals(List.of("press-cancel", "capture-cancel"), events);
            assertFalse(router.capturePointer(699, captured),
                "capture must be retired after the last press is cancelled");
        }

        root.close();
    }

    @Test
    void pointerDownCallbackCanReplaceItsOwnPressWithoutOuterCleanup() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 80, 80));
        root.addChild(target);
        List<String> events = new ArrayList<>();

        try (UiPointerRouter router = new UiPointerRouter()) {
            boolean[] replaced = {false};
            target.addEventListener(UiEventType.POINTER_DOWN, false, event -> {
                events.add("down");
                if (!replaced[0]) {
                    replaced[0] = true;
                    router.press(root, PointerEventData.button(736, 10, 10, PointerButton.PRIMARY));
                }
            });
            target.addEventListener(UiEventType.POINTER_CANCEL, false,
                event -> events.add("cancel"));
            target.addEventListener(UiEventType.POINTER_UP, false,
                event -> events.add("up"));
            target.addEventListener(UiEventType.CLICK, false,
                event -> events.add("click"));

            router.press(root, PointerEventData.button(736, 10, 10, PointerButton.PRIMARY));
            assertEquals(List.of("down", "cancel", "down"), events,
                "the nested press must replace and cancel the in-flight outer press");

            router.release(root, PointerEventData.button(736, 10, 10, PointerButton.PRIMARY));
            assertEquals(List.of("down", "cancel", "down", "up", "click"), events,
                "the replacement press must remain registered after the outer DOWN callback returns");
        }

        root.close();
    }

    @Test
    void pointerDownCallbackCanAcquireCaptureForItsActivePress() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 140, 50))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement capture = new UiElement().setBounds(new Bounds2(90, 0, 125, 40));
        root.addChild(target).addChild(capture);
        List<String> events = new ArrayList<>();

        try (UiPointerRouter router = new UiPointerRouter()) {
            target.addEventListener(UiEventType.POINTER_DOWN, false, event -> {
                events.add("target-down");
                assertTrue(router.capturePointer(737, capture));
            });
            target.addEventListener(UiEventType.CLICK, false, event -> events.add("target-click"));
            capture.addEventListener(UiEventType.POINTER_UP, false, event -> events.add("capture-up"));

            router.press(root, PointerEventData.button(737, 10, 10, PointerButton.PRIMARY));
            assertTrue(router.releasePointerCapture(737),
                "capture acquired during DOWN must survive the remainder of the outer press call");
            assertTrue(router.capturePointer(737, capture));
            router.release(root, PointerEventData.button(737, 10, 10, PointerButton.PRIMARY));

            assertEquals(List.of("target-down", "capture-up", "target-click"), events);
        }

        root.close();
    }

    @Test
    void throwingPointerDownCallbackPreservesReentrantPressAndCapture() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 140, 50))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement capture = new UiElement().setBounds(new Bounds2(90, 0, 125, 40));
        root.addChild(target).addChild(capture);
        List<String> events = new ArrayList<>();
        IllegalStateException failure = new IllegalStateException("outer down failed");

        try (UiPointerRouter router = new UiPointerRouter()) {
            boolean[] replaced = {false};
            target.addEventListener(UiEventType.POINTER_DOWN, false, event -> {
                events.add("target-down");
                if (!replaced[0]) {
                    replaced[0] = true;
                    router.press(root, PointerEventData.button(738, 10, 10, PointerButton.PRIMARY));
                    assertTrue(router.capturePointer(738, capture));
                    throw failure;
                }
            });
            target.addEventListener(UiEventType.POINTER_CANCEL, false,
                event -> events.add("target-cancel"));
            target.addEventListener(UiEventType.CLICK, false,
                event -> events.add("target-click"));
            capture.addEventListener(UiEventType.POINTER_UP, false,
                event -> events.add("capture-up"));

            assertSame(failure, assertThrows(IllegalStateException.class,
                () -> router.press(root,
                    PointerEventData.button(738, 10, 10, PointerButton.PRIMARY))));
            assertEquals(List.of("target-down", "target-cancel", "target-down"), events);

            router.release(root, PointerEventData.button(738, 10, 10, PointerButton.PRIMARY));
            assertEquals(List.of("target-down", "target-cancel", "target-down",
                "capture-up", "target-click"), events,
                "the throwing stale callback must not retire the replacement press or its capture");
        }

        root.close();
    }

    @Test
    void throwingPointerDownListenerRetiresOnlyTheOriginalPress() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 80, 80));
        root.addChild(target);
        List<UiEventType> events = new ArrayList<>();
        target.addEventListener(UiEventType.POINTER_DOWN, false, event -> {
            events.add(event.type());
            throw new IllegalStateException("down failure");
        });
        target.addEventListener(UiEventType.POINTER_UP, false, event -> events.add(event.type()));
        target.addEventListener(UiEventType.CLICK, false, event -> events.add(event.type()));

        try (UiPointerRouter router = new UiPointerRouter()) {
            IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> router.press(root, PointerEventData.button(701, 10, 10, PointerButton.PRIMARY)));
            assertEquals("down failure", failure.getMessage());
            router.release(root, PointerEventData.button(701, 10, 10, PointerButton.PRIMARY));
        }

        assertEquals(List.of(UiEventType.POINTER_DOWN), events);
        root.close();
    }

    @Test
    void throwingEnterAndExitListenersLeaveHoverTransitionsConsistent() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement first = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement second = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        root.addChild(first).addChild(second);
        List<String> events = new ArrayList<>();
        first.addEventListener(UiEventType.POINTER_ENTER, false, event -> {
            events.add("first-enter");
            throw new IllegalStateException("enter failure");
        });
        first.addEventListener(UiEventType.POINTER_EXIT, false, event -> {
            events.add("first-exit");
            throw new IllegalArgumentException("exit failure");
        });
        second.addEventListener(UiEventType.POINTER_ENTER, false,
            event -> events.add("second-enter"));

        try (UiPointerRouter router = new UiPointerRouter()) {
            IllegalStateException enterFailure = assertThrows(IllegalStateException.class,
                () -> router.move(root, PointerEventData.position(702, 10, 10)));
            assertEquals("enter failure", enterFailure.getMessage());
            assertDoesNotThrow(() -> router.move(root, PointerEventData.position(702, 20, 10)));
            IllegalArgumentException exitFailure = assertThrows(IllegalArgumentException.class,
                () -> router.move(root, PointerEventData.position(702, 60, 10)));
            assertEquals("exit failure", exitFailure.getMessage());
            assertDoesNotThrow(() -> router.move(root, PointerEventData.position(702, 60, 10)));
        }

        assertEquals(List.of("first-enter", "first-exit", "second-enter"), events);
        root.close();
    }

    @Test
    void rootSwitchReusesPointerStateCreatedReentrantlyDuringCancellation() {
        UiElement firstRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement firstTarget = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        firstRoot.addChild(firstTarget);
        UiElement secondRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement secondTarget = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        secondRoot.addChild(secondTarget);
        List<String> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter();
        firstTarget.addEventListener(UiEventType.POINTER_EXIT, false, event -> {
            events.add("first-exit");
            router.move(secondRoot, PointerEventData.position(703, 10, 10));
        });
        secondTarget.addEventListener(UiEventType.POINTER_ENTER, false,
            event -> events.add("second-enter"));

        router.move(firstRoot, PointerEventData.position(703, 10, 10));
        router.move(secondRoot, PointerEventData.position(703, 10, 10));

        assertEquals(List.of("first-exit", "second-enter"), events,
            "the outer root switch must reuse the state established by its cancellation callback");
        router.close();
        firstRoot.close();
        secondRoot.close();
    }

    @Test
    void throwingPointerDownForOneButtonPreservesOtherButtonPress() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement primary = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement secondary = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        root.addChild(primary).addChild(secondary);
        List<String> events = new ArrayList<>();
        primary.addEventListener(UiEventType.POINTER_DOWN, false, event -> {
            events.add("primary-down");
            throw new IllegalStateException("primary down failure");
        });
        secondary.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("secondary-down"));
        secondary.addEventListener(UiEventType.POINTER_UP, false,
            event -> events.add("secondary-up"));
        secondary.addEventListener(UiEventType.CLICK, false,
            event -> events.add("secondary-click"));

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(704, 60, 10, PointerButton.SECONDARY));
            IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> router.press(root, PointerEventData.button(704, 10, 10, PointerButton.PRIMARY)));
            assertEquals("primary down failure", failure.getMessage());

            router.release(root, PointerEventData.button(704, 60, 10, PointerButton.SECONDARY));
            router.release(root, PointerEventData.button(704, 10, 10, PointerButton.PRIMARY));
        }

        assertEquals(List.of("secondary-down", "primary-down",
            "secondary-up", "secondary-click"), events);
        root.close();
    }

    @Test
    void throwingPointerUpForOneButtonPreservesOtherButtonPress() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement primary = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement secondary = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        root.addChild(primary).addChild(secondary);
        List<String> events = new ArrayList<>();
        primary.addEventListener(UiEventType.POINTER_UP, false, event -> {
            events.add("primary-up");
            throw new IllegalStateException("primary up failure");
        });
        secondary.addEventListener(UiEventType.POINTER_UP, false,
            event -> events.add("secondary-up"));
        secondary.addEventListener(UiEventType.CLICK, false,
            event -> events.add("secondary-click"));

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(705, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(705, 60, 10, PointerButton.SECONDARY));
            IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> router.release(root, PointerEventData.button(705, 10, 10, PointerButton.PRIMARY)));
            assertEquals("primary up failure", failure.getMessage());

            router.release(root, PointerEventData.button(705, 60, 10, PointerButton.SECONDARY));
        }

        assertEquals(List.of("primary-up", "secondary-up", "secondary-click"), events);
        root.close();
    }


    @Test
    void throwingDragStartForOneButtonPreservesOtherButtonDragLifecycle() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement primary = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement secondary = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        root.addChild(primary).addChild(secondary);
        List<String> events = new ArrayList<>();
        primary.addEventListener(UiEventType.DRAG_START, false, event -> {
            events.add("primary-drag-start");
            throw new IllegalStateException("primary drag start failure");
        });
        secondary.addEventListener(UiEventType.DRAG_START, false,
            event -> events.add("secondary-drag-start"));
        secondary.addEventListener(UiEventType.DRAG_MOVE, false,
            event -> events.add("secondary-drag-move"));
        secondary.addEventListener(UiEventType.POINTER_UP, false,
            event -> events.add("secondary-up"));
        secondary.addEventListener(UiEventType.DRAG_END, false,
            event -> events.add("secondary-drag-end"));

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(706, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(706, 60, 10, PointerButton.SECONDARY));

            IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> router.move(root, PointerEventData.position(706, 30, 10)));
            assertEquals("primary drag start failure", failure.getMessage());

            router.move(root, PointerEventData.position(706, 32, 10));
            router.release(root, PointerEventData.button(706, 60, 10, PointerButton.SECONDARY));
            router.release(root, PointerEventData.button(706, 32, 10, PointerButton.PRIMARY));
        }

        assertEquals(List.of("primary-drag-start", "secondary-drag-start",
            "secondary-drag-move", "secondary-up", "secondary-drag-end"), events);
        root.close();
    }


    @Test
    void throwingDragEndForOneButtonPreservesOtherButtonLifecycle() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement primary = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement secondary = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        root.addChild(primary).addChild(secondary);
        List<String> events = new ArrayList<>();
        primary.addEventListener(UiEventType.DRAG_START, false,
            event -> events.add("primary-drag-start"));
        primary.addEventListener(UiEventType.POINTER_UP, false,
            event -> events.add("primary-up"));
        primary.addEventListener(UiEventType.DRAG_END, false, event -> {
            events.add("primary-drag-end");
            throw new IllegalStateException("primary drag end failure");
        });
        secondary.addEventListener(UiEventType.DRAG_START, false,
            event -> events.add("secondary-drag-start"));
        secondary.addEventListener(UiEventType.POINTER_UP, false,
            event -> events.add("secondary-up"));
        secondary.addEventListener(UiEventType.DRAG_END, false,
            event -> events.add("secondary-drag-end"));

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(707, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(707, 60, 10, PointerButton.SECONDARY));
            router.move(root, PointerEventData.position(707, 30, 10));

            IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> router.release(root,
                    PointerEventData.button(707, 30, 10, PointerButton.PRIMARY)));
            assertEquals("primary drag end failure", failure.getMessage());

            router.release(root, PointerEventData.button(707, 60, 10, PointerButton.SECONDARY));
        }

        assertEquals(List.of("primary-drag-start", "secondary-drag-start",
            "primary-up", "primary-drag-end", "secondary-up", "secondary-drag-end"), events);
        root.close();
    }


    @Test
    void pointerCaptureRemainsActiveUntilEveryButtonPressIsReleased() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement primary = new UiElement().setBounds(new Bounds2(0, 0, 30, 30));
        UiElement secondary = new UiElement().setBounds(new Bounds2(35, 0, 65, 30));
        UiElement captured = new UiElement().setBounds(new Bounds2(70, 0, 95, 30));
        root.addChild(primary).addChild(secondary).addChild(captured);
        List<UiEventType> events = new ArrayList<>();

        captured.addEventListener(UiEventType.POINTER_UP, false,
            event -> events.add(event.type()));
        captured.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> events.add(event.type()));

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(708, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(708, 45, 10, PointerButton.SECONDARY));
            assertTrue(router.capturePointer(708, captured));

            router.release(root, PointerEventData.button(708, 90, 90, PointerButton.PRIMARY));
            router.move(root, PointerEventData.position(708, 90, 90));
            router.release(root, PointerEventData.button(708, 90, 90, PointerButton.SECONDARY));
            router.move(root, PointerEventData.position(708, 90, 90));
        }

        assertEquals(List.of(UiEventType.POINTER_UP, UiEventType.POINTER_MOVE,
            UiEventType.POINTER_UP), events);
        root.close();
    }


    @Test
    void pointerUpCallbackCanReplaceCaptureWhileAnotherButtonRemainsPressed() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement primary = new UiElement().setBounds(new Bounds2(0, 0, 25, 25));
        UiElement secondary = new UiElement().setBounds(new Bounds2(30, 0, 55, 25));
        UiElement firstCapture = new UiElement().setBounds(new Bounds2(60, 0, 75, 25));
        UiElement replacementCapture = new UiElement().setBounds(new Bounds2(80, 0, 95, 25));
        root.addChild(primary).addChild(secondary).addChild(firstCapture).addChild(replacementCapture);
        List<String> events = new ArrayList<>();

        try (UiPointerRouter router = new UiPointerRouter()) {
            firstCapture.addEventListener(UiEventType.POINTER_UP, false, event -> {
                events.add("first-up");
                assertTrue(router.releasePointerCapture(709));
                assertTrue(router.capturePointer(709, replacementCapture));
            });
            replacementCapture.addEventListener(UiEventType.POINTER_MOVE, false,
                event -> events.add("replacement-move"));

            router.press(root, PointerEventData.button(709, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(709, 40, 10, PointerButton.SECONDARY));
            assertTrue(router.capturePointer(709, firstCapture));

            router.release(root, PointerEventData.button(709, 90, 90, PointerButton.PRIMARY));
            router.move(root, PointerEventData.position(709, 90, 90));
        }

        assertEquals(List.of("first-up", "replacement-move"), events);
        root.close();
    }


    @Test
    void cancellingPointerFromCapturedPointerUpCancelsEveryButtonAndRetiresCapture() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement primary = new UiElement().setBounds(new Bounds2(0, 0, 25, 25));
        UiElement secondary = new UiElement().setBounds(new Bounds2(30, 0, 55, 25));
        UiElement captured = new UiElement().setBounds(new Bounds2(60, 0, 95, 25));
        root.addChild(primary).addChild(secondary).addChild(captured);
        List<String> events = new ArrayList<>();

        try (UiPointerRouter router = new UiPointerRouter()) {
            primary.addEventListener(UiEventType.POINTER_CANCEL, false,
                event -> events.add("primary-cancel"));
            secondary.addEventListener(UiEventType.POINTER_CANCEL, false,
                event -> events.add("secondary-cancel"));
            captured.addEventListener(UiEventType.POINTER_UP, false, event -> {
                events.add("capture-up");
                assertTrue(router.cancel(710));
            });
            captured.addEventListener(UiEventType.POINTER_CANCEL, false,
                event -> events.add("capture-cancel"));
            captured.addEventListener(UiEventType.POINTER_MOVE, false,
                event -> events.add("capture-move"));

            router.press(root, PointerEventData.button(710, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(710, 40, 10, PointerButton.SECONDARY));
            assertTrue(router.capturePointer(710, captured));

            router.release(root, PointerEventData.button(710, 90, 90, PointerButton.PRIMARY));
            router.move(root, PointerEventData.position(710, 90, 90));
        }

        assertEquals(List.of("capture-up", "primary-cancel", "secondary-cancel",
            "capture-cancel"), events);
        root.close();
    }


    @Test
    void releasingCaptureDuringPointerUpRoutesLaterMovesToHitTestedTarget() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement primary = new UiElement().setBounds(new Bounds2(0, 0, 25, 25));
        UiElement secondary = new UiElement().setBounds(new Bounds2(30, 0, 55, 25));
        UiElement captured = new UiElement().setBounds(new Bounds2(60, 0, 75, 25));
        UiElement underPointer = new UiElement().setBounds(new Bounds2(80, 0, 99, 25));
        root.addChild(primary).addChild(secondary).addChild(captured).addChild(underPointer);
        List<String> events = new ArrayList<>();

        try (UiPointerRouter router = new UiPointerRouter()) {
            captured.addEventListener(UiEventType.POINTER_UP, false, event -> {
                events.add("capture-up");
                assertTrue(router.releasePointerCapture(711));
            });
            captured.addEventListener(UiEventType.POINTER_MOVE, false,
                event -> events.add("capture-move"));
            underPointer.addEventListener(UiEventType.POINTER_MOVE, false,
                event -> events.add("under-pointer-move"));

            router.press(root, PointerEventData.button(711, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(711, 40, 10, PointerButton.SECONDARY));
            assertTrue(router.capturePointer(711, captured));

            router.release(root, PointerEventData.button(711, 90, 10, PointerButton.PRIMARY));
            router.move(root, PointerEventData.position(711, 90, 10));
            router.release(root, PointerEventData.button(711, 40, 10, PointerButton.SECONDARY));
        }

        assertEquals(List.of("capture-up", "under-pointer-move"), events);
        root.close();
    }

    @Test
    void throwingPointerUpAfterReplacingCapturePreservesReplacementAndOtherButton() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement primary = new UiElement().setBounds(new Bounds2(0, 0, 25, 25));
        UiElement secondary = new UiElement().setBounds(new Bounds2(30, 0, 55, 25));
        UiElement firstCapture = new UiElement().setBounds(new Bounds2(60, 0, 75, 25));
        UiElement replacementCapture = new UiElement().setBounds(new Bounds2(80, 0, 99, 25));
        root.addChild(primary).addChild(secondary).addChild(firstCapture).addChild(replacementCapture);
        List<String> events = new ArrayList<>();

        try (UiPointerRouter router = new UiPointerRouter()) {
            firstCapture.addEventListener(UiEventType.POINTER_UP, false, event -> {
                events.add("first-up");
                assertTrue(router.releasePointerCapture(712));
                assertTrue(router.capturePointer(712, replacementCapture));
                throw new IllegalStateException("captured up failure");
            });
            replacementCapture.addEventListener(UiEventType.POINTER_MOVE, false,
                event -> events.add("replacement-move"));
            replacementCapture.addEventListener(UiEventType.POINTER_UP, false,
                event -> events.add("replacement-up"));
            replacementCapture.addEventListener(UiEventType.DRAG_END, false,
                event -> events.add("replacement-drag-end"));
            secondary.addEventListener(UiEventType.DRAG_START, false,
                event -> events.add("secondary-drag-start"));

            router.press(root, PointerEventData.button(712, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(712, 40, 10, PointerButton.SECONDARY));
            assertTrue(router.capturePointer(712, firstCapture));

            IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> router.release(root,
                    PointerEventData.button(712, 90, 10, PointerButton.PRIMARY)));
            assertEquals("captured up failure", failure.getMessage());

            router.move(root, PointerEventData.position(712, 90, 10));
            router.release(root, PointerEventData.button(712, 40, 10, PointerButton.SECONDARY));
        }

        assertEquals(List.of("first-up", "replacement-move", "replacement-up",
            "replacement-drag-end"), events);
        root.close();
    }


    @Test
    void dragEndCallbackCanReplaceCaptureForAnotherHeldButton() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement primary = new UiElement().setBounds(new Bounds2(0, 0, 25, 25));
        UiElement secondary = new UiElement().setBounds(new Bounds2(30, 0, 55, 25));
        UiElement firstCapture = new UiElement().setBounds(new Bounds2(60, 0, 75, 25));
        UiElement replacementCapture = new UiElement().setBounds(new Bounds2(80, 0, 99, 25));
        root.addChild(primary).addChild(secondary).addChild(firstCapture).addChild(replacementCapture);
        List<String> events = new ArrayList<>();

        try (UiPointerRouter router = new UiPointerRouter()) {
            firstCapture.addEventListener(UiEventType.DRAG_END, false, event -> {
                events.add("first-drag-end");
                assertTrue(router.releasePointerCapture(713));
                assertTrue(router.capturePointer(713, replacementCapture));
            });
            replacementCapture.addEventListener(UiEventType.POINTER_MOVE, false,
                event -> events.add("replacement-move"));

            router.press(root, PointerEventData.button(713, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(713, 40, 10, PointerButton.SECONDARY));
            assertTrue(router.capturePointer(713, firstCapture));
            router.move(root, PointerEventData.position(713, 30, 10));

            router.release(root, PointerEventData.button(713, 30, 10, PointerButton.PRIMARY));
            router.move(root, PointerEventData.position(713, 90, 90));
            router.release(root, PointerEventData.button(713, 40, 10, PointerButton.SECONDARY));
        }

        assertEquals(List.of("first-drag-end", "replacement-move"), events);
        root.close();
    }


    @Test
    void invalidCaptureCancellationProcessesReplacementCaptureChainAndAggregatesFailures() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement invalidPrimary = new UiElement().setBounds(new Bounds2(0, 0, 20, 20));
        UiElement oldSecondary = new UiElement().setBounds(new Bounds2(20, 0, 40, 20));
        UiElement replacementPress = new UiElement().setBounds(new Bounds2(40, 0, 60, 20));
        UiElement firstCapture = new UiElement().setBounds(new Bounds2(60, 0, 75, 20));
        UiElement secondCapture = new UiElement().setBounds(new Bounds2(75, 0, 90, 20));
        UiElement heldMiddle = new UiElement().setBounds(new Bounds2(0, 30, 20, 50));
        root.addChild(invalidPrimary).addChild(oldSecondary).addChild(replacementPress)
            .addChild(firstCapture).addChild(secondCapture).addChild(heldMiddle);
        List<String> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter();
        IllegalStateException firstFailure = new IllegalStateException("first capture cancellation failed");
        IllegalArgumentException secondFailure = new IllegalArgumentException("second capture cancellation failed");

        invalidPrimary.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("invalid-primary-cancel");
            router.press(root, PointerEventData.button(607, 50, 10, PointerButton.SECONDARY));
            assertTrue(router.capturePointer(607, firstCapture));
            firstCapture.setEnabled(false);
        });
        oldSecondary.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("old-secondary-cancel"));
        firstCapture.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("first-capture-cancel");
            assertTrue(router.capturePointer(607, secondCapture));
            secondCapture.setEnabled(false);
            throw firstFailure;
        });
        secondCapture.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("second-capture-cancel");
            throw secondFailure;
        });
        replacementPress.addEventListener(UiEventType.POINTER_UP, false,
            event -> events.add("replacement-up"));
        replacementPress.addEventListener(UiEventType.CLICK, false,
            event -> events.add("replacement-click"));

        router.press(root, PointerEventData.button(607, 10, 10, PointerButton.PRIMARY));
        router.press(root, PointerEventData.button(607, 30, 10, PointerButton.SECONDARY));
        router.press(root, PointerEventData.button(607, 10, 40, PointerButton.MIDDLE));
        assertTrue(router.capturePointer(607, oldSecondary));
        invalidPrimary.setEnabled(false);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
            () -> router.move(root, PointerEventData.position(607, 50, 10)));
        assertSame(firstFailure, failure);
        assertEquals(1, failure.getSuppressed().length);
        assertSame(secondFailure, failure.getSuppressed()[0]);
        assertEquals(List.of("invalid-primary-cancel", "old-secondary-cancel",
            "first-capture-cancel", "second-capture-cancel"), events,
            "each invalid live capture must be cancelled once, in replacement order");

        router.move(root, PointerEventData.position(607, 50, 10));
        router.release(root, PointerEventData.button(607, 50, 10, PointerButton.SECONDARY));
        router.release(root, PointerEventData.button(607, 10, 40, PointerButton.MIDDLE));
        assertEquals(List.of("invalid-primary-cancel", "old-secondary-cancel",
            "first-capture-cancel", "second-capture-cancel",
            "replacement-up", "replacement-click"), events);
        router.close();
        root.close();
    }

    @Test
    void invalidCaptureCancellationStopsAfterReentrantPointerCancellation() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement invalidPress = new UiElement().setBounds(new Bounds2(0, 0, 20, 20));
        UiElement heldPress = new UiElement().setBounds(new Bounds2(20, 0, 40, 20));
        UiElement invalidCapture = new UiElement().setBounds(new Bounds2(40, 0, 60, 20));
        root.addChild(invalidPress).addChild(heldPress).addChild(invalidCapture);
        List<String> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter();
        IllegalStateException callbackFailure =
            new IllegalStateException("capture cancellation failed after pointer cancel");

        invalidPress.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("invalid-press-cancel"));
        heldPress.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("held-press-cancel"));
        invalidCapture.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("capture-cancel");
            assertTrue(router.cancel(608));
            throw callbackFailure;
        });

        router.press(root, PointerEventData.button(608, 10, 10, PointerButton.PRIMARY));
        router.press(root, PointerEventData.button(608, 30, 10, PointerButton.SECONDARY));
        assertTrue(router.capturePointer(608, invalidCapture));
        invalidCapture.setEnabled(false);
        invalidPress.setEnabled(false);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
            () -> router.move(root, PointerEventData.position(608, 10, 10)));
        assertSame(callbackFailure, failure);
        assertEquals(List.of("invalid-press-cancel", "capture-cancel", "held-press-cancel"), events,
            "nested cancel must retire the remaining press and stale invalidation must stop");

        assertTrue(router.move(root, PointerEventData.position(608, 30, 10)).isPresent());
        assertEquals(List.of("invalid-press-cancel", "capture-cancel", "held-press-cancel"), events);
        router.close();
        root.close();
    }

    @Test
    void invalidCaptureCallbackCannotReinstallAndRecancelTheSameTargetIndefinitely() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement invalidPress = new UiElement().setBounds(new Bounds2(0, 0, 20, 20));
        UiElement heldPress = new UiElement().setBounds(new Bounds2(20, 0, 40, 20));
        UiElement capture = new UiElement().setBounds(new Bounds2(40, 0, 60, 20));
        root.addChild(invalidPress).addChild(heldPress).addChild(capture);
        List<String> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter();

        invalidPress.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("invalid-press-cancel"));
        capture.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("capture-cancel");
            capture.setEnabled(true);
            assertTrue(router.capturePointer(609, capture));
            capture.setEnabled(false);
        });

        router.press(root, PointerEventData.button(609, 10, 10, PointerButton.PRIMARY));
        router.press(root, PointerEventData.button(609, 30, 10, PointerButton.SECONDARY));
        assertTrue(router.capturePointer(609, capture));
        invalidPress.setEnabled(false);
        capture.setEnabled(false);

        assertDoesNotThrow(() -> router.move(root, PointerEventData.position(609, 30, 10)),
            "reinstalling the same invalid capture must not cause an unbounded cancellation loop");
        assertEquals(List.of("invalid-press-cancel", "capture-cancel"), events);

        router.release(root, PointerEventData.button(609, 30, 10, PointerButton.SECONDARY));
        assertEquals(List.of("invalid-press-cancel", "capture-cancel"), events);
        router.close();
        root.close();
    }

    @Test
    void invalidPressCallbackCanCancelOldStateAndEstablishNewStateWithCapture() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement invalidPress = new UiElement().setBounds(new Bounds2(0, 0, 20, 20));
        UiElement oldHeldPress = new UiElement().setBounds(new Bounds2(20, 0, 40, 20));
        UiElement oldCapture = new UiElement().setBounds(new Bounds2(40, 0, 60, 20));
        UiElement replacementPress = new UiElement().setBounds(new Bounds2(60, 0, 80, 20));
        UiElement replacementCapture = new UiElement().setBounds(new Bounds2(80, 0, 100, 20));
        root.addChild(invalidPress).addChild(oldHeldPress).addChild(oldCapture)
            .addChild(replacementPress).addChild(replacementCapture);
        List<String> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter();

        invalidPress.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("invalid-press-cancel");
            assertTrue(router.capturePointer(610, oldCapture));
            assertTrue(router.cancel(610));
            router.press(root, PointerEventData.button(610, 70, 10, PointerButton.PRIMARY));
            assertTrue(router.capturePointer(610, replacementCapture));
        });
        oldHeldPress.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("old-held-press-cancel"));
        oldCapture.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("old-capture-cancel"));
        replacementPress.addEventListener(UiEventType.POINTER_DOWN, false,
            event -> events.add("replacement-down"));
        replacementCapture.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> events.add("replacement-capture-move"));
        replacementCapture.addEventListener(UiEventType.POINTER_UP, false,
            event -> events.add("replacement-capture-up"));
        replacementPress.addEventListener(UiEventType.CLICK, false,
            event -> events.add("replacement-click"));

        router.press(root, PointerEventData.button(610, 10, 10, PointerButton.PRIMARY));
        router.press(root, PointerEventData.button(610, 30, 10, PointerButton.SECONDARY));
        invalidPress.setEnabled(false);

        router.move(root, PointerEventData.position(610, 90, 10));
        router.move(root, PointerEventData.position(610, 90, 10));
        router.release(root, PointerEventData.button(610, 70, 10, PointerButton.PRIMARY));

        assertEquals(List.of("invalid-press-cancel", "old-held-press-cancel",
            "old-capture-cancel", "replacement-down", "replacement-capture-move",
            "replacement-capture-up"), events,
            "the replacement press moved beyond the drag threshold, so it must not produce a click");
        router.close();
        root.close();
    }

    @Test
    void throwingInvalidPressCallbackPreservesReentrantReplacementState() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement invalidPress = new UiElement().setBounds(new Bounds2(0, 0, 20, 20));
        UiElement heldPress = new UiElement().setBounds(new Bounds2(20, 0, 40, 20));
        UiElement replacementPress = new UiElement().setBounds(new Bounds2(40, 0, 60, 20));
        UiElement replacementCapture = new UiElement().setBounds(new Bounds2(60, 0, 80, 20));
        root.addChild(invalidPress).addChild(heldPress).addChild(replacementPress)
            .addChild(replacementCapture);
        List<String> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter();
        IllegalStateException callbackFailure =
            new IllegalStateException("invalid press callback failed after replacement");

        invalidPress.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("invalid-press-cancel");
            assertTrue(router.cancel(611));
            router.press(root, PointerEventData.button(611, 50, 10, PointerButton.PRIMARY));
            assertTrue(router.capturePointer(611, replacementCapture));
            throw callbackFailure;
        });
        heldPress.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("old-held-press-cancel"));
        replacementCapture.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> events.add("replacement-move"));
        replacementCapture.addEventListener(UiEventType.POINTER_UP, false,
            event -> events.add("replacement-up"));
        replacementPress.addEventListener(UiEventType.CLICK, false,
            event -> events.add("replacement-click"));

        router.press(root, PointerEventData.button(611, 10, 10, PointerButton.PRIMARY));
        router.press(root, PointerEventData.button(611, 30, 10, PointerButton.SECONDARY));
        invalidPress.setEnabled(false);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
            () -> router.move(root, PointerEventData.position(611, 50, 10)));
        assertSame(callbackFailure, failure);
        assertEquals(List.of("invalid-press-cancel", "old-held-press-cancel"), events);

        router.move(root, PointerEventData.position(611, 50, 10));
        router.release(root, PointerEventData.button(611, 50, 10, PointerButton.PRIMARY));
        assertEquals(List.of("invalid-press-cancel", "old-held-press-cancel",
            "replacement-move", "replacement-up", "replacement-click"), events);
        router.close();
        root.close();
    }

    @Test
    void pointerExitDuringCancelStateCanEstablishReplacementStateWithoutStaleCleanup() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 120, 40))
            .setHitTestEnabled(false);
        UiElement oldPress = new UiElement().setBounds(new Bounds2(0, 0, 25, 30));
        UiElement oldCapture = new UiElement().setBounds(new Bounds2(30, 0, 50, 30));
        UiElement replacementPress = new UiElement().setBounds(new Bounds2(60, 0, 85, 30));
        UiElement replacementCapture = new UiElement().setBounds(new Bounds2(90, 0, 115, 30));
        root.addChild(oldPress).addChild(oldCapture).addChild(replacementPress)
            .addChild(replacementCapture);
        List<String> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter();

        oldPress.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("old-press-cancel"));
        oldCapture.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("old-capture-cancel"));
        oldPress.addEventListener(UiEventType.POINTER_EXIT, false, event -> {
            events.add("old-press-exit");
            router.press(root, PointerEventData.button(612, 70, 10, PointerButton.PRIMARY));
            assertTrue(router.capturePointer(612, replacementCapture));
        });
        replacementCapture.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> events.add("replacement-capture-move"));
        replacementCapture.addEventListener(UiEventType.POINTER_UP, false,
            event -> events.add("replacement-capture-up"));
        replacementPress.addEventListener(UiEventType.CLICK, false,
            event -> events.add("replacement-click"));

        router.press(root, PointerEventData.button(612, 10, 10, PointerButton.PRIMARY));
        assertTrue(router.capturePointer(612, oldCapture));
        router.move(root, PointerEventData.position(612, 10, 10));

        assertTrue(router.cancel(612));
        assertEquals(List.of("old-press-exit", "old-press-cancel", "old-capture-cancel"), events);

        router.move(root, PointerEventData.position(612, 70, 10));
        router.release(root, PointerEventData.button(612, 70, 10, PointerButton.PRIMARY));
        assertEquals(List.of("old-press-exit", "old-press-cancel", "old-capture-cancel",
            "replacement-capture-move", "replacement-capture-up", "replacement-click"), events);
        router.close();
        root.close();
    }

    @Test
    void firstPointerCancelDuringCancelStateCanReplaceStateBeforeRemainingNotifications() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 120, 40))
            .setHitTestEnabled(false);
        UiElement firstPress = new UiElement().setBounds(new Bounds2(0, 0, 25, 30));
        UiElement secondPress = new UiElement().setBounds(new Bounds2(30, 0, 55, 30));
        UiElement oldCapture = new UiElement().setBounds(new Bounds2(60, 0, 80, 30));
        UiElement replacementPress = new UiElement().setBounds(new Bounds2(85, 0, 100, 30));
        UiElement replacementCapture = new UiElement().setBounds(new Bounds2(100, 0, 120, 30));
        root.addChild(firstPress).addChild(secondPress).addChild(oldCapture)
            .addChild(replacementPress).addChild(replacementCapture);
        List<String> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter();

        firstPress.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("first-old-cancel");
            router.press(root, PointerEventData.button(613, 90, 10, PointerButton.PRIMARY));
            assertTrue(router.capturePointer(613, replacementCapture));
        });
        secondPress.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("second-old-cancel"));
        oldCapture.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("old-capture-cancel"));
        replacementCapture.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> events.add("replacement-move"));
        replacementCapture.addEventListener(UiEventType.POINTER_UP, false,
            event -> events.add("replacement-up"));
        replacementPress.addEventListener(UiEventType.CLICK, false,
            event -> events.add("replacement-click"));

        router.press(root, PointerEventData.button(613, 10, 10, PointerButton.PRIMARY));
        router.press(root, PointerEventData.button(613, 40, 10, PointerButton.SECONDARY));
        assertTrue(router.capturePointer(613, oldCapture));

        assertTrue(router.cancel(613));
        assertEquals(List.of("first-old-cancel", "second-old-cancel", "old-capture-cancel"), events);

        router.move(root, PointerEventData.position(613, 90, 10));
        router.release(root, PointerEventData.button(613, 90, 10, PointerButton.PRIMARY));
        assertEquals(List.of("first-old-cancel", "second-old-cancel", "old-capture-cancel",
            "replacement-move", "replacement-up", "replacement-click"), events);
        router.close();
        root.close();
    }

    @Test
    void cancelAllKeepsReentrantReplacementsForEveryPointerInTheSnapshot() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 140, 40))
            .setHitTestEnabled(false);
        UiElement oldPress = new UiElement().setBounds(new Bounds2(0, 0, 25, 30));
        UiElement oldCapture = new UiElement().setBounds(new Bounds2(30, 0, 50, 30));
        UiElement replacementPress = new UiElement().setBounds(new Bounds2(60, 0, 85, 30));
        UiElement replacementCapture = new UiElement().setBounds(new Bounds2(100, 0, 130, 30));
        root.addChild(oldPress).addChild(oldCapture).addChild(replacementPress)
            .addChild(replacementCapture);
        List<String> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter();
        boolean[] reentered = {false};

        oldPress.addEventListener(UiEventType.POINTER_EXIT, false, event ->
            events.add("old-exit:" + ((PointerEventData) event.payload()).pointerId()));
        oldPress.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            int pointerId = ((PointerEventData) event.payload()).pointerId();
            events.add("old-press-cancel:" + pointerId);
            if (pointerId == 614 && !reentered[0]) {
                reentered[0] = true;
                for (int replacementId : List.of(614, 615)) {
                    router.press(root, PointerEventData.button(replacementId, 70, 10,
                        PointerButton.PRIMARY));
                    assertTrue(router.capturePointer(replacementId, replacementCapture));
                }
                throw new IllegalArgumentException("first snapshot cancellation failed");
            }
        });
        oldCapture.addEventListener(UiEventType.POINTER_CANCEL, false, event ->
            events.add("old-capture-cancel:" + ((PointerEventData) event.payload()).pointerId()));
        replacementCapture.addEventListener(UiEventType.POINTER_MOVE, false, event ->
            events.add("replacement-move:" + ((PointerEventData) event.payload()).pointerId()));
        replacementCapture.addEventListener(UiEventType.POINTER_UP, false, event ->
            events.add("replacement-up:" + ((PointerEventData) event.payload()).pointerId()));
        replacementPress.addEventListener(UiEventType.CLICK, false, event ->
            events.add("replacement-click:" + ((PointerEventData) event.payload()).pointerId()));

        for (int pointerId : List.of(614, 615)) {
            router.press(root, PointerEventData.button(pointerId, 10, 10, PointerButton.PRIMARY));
            assertTrue(router.capturePointer(pointerId, oldCapture));
            router.move(root, PointerEventData.position(pointerId, 10, 10));
        }

        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
            router::cancelAll);
        assertEquals("first snapshot cancellation failed", failure.getMessage());
        assertEquals(List.of("old-exit:614", "old-press-cancel:614",
            "old-capture-cancel:614", "old-exit:615", "old-press-cancel:615",
            "old-capture-cancel:615"), events,
            "the original snapshot must finish without touching replacement states");

        for (int pointerId : List.of(614, 615)) {
            router.move(root, PointerEventData.position(pointerId, 70, 10));
            router.release(root, PointerEventData.button(pointerId, 70, 10, PointerButton.PRIMARY));
        }
        assertEquals(List.of("old-exit:614", "old-press-cancel:614",
            "old-capture-cancel:614", "old-exit:615", "old-press-cancel:615",
            "old-capture-cancel:615", "replacement-move:614", "replacement-up:614",
            "replacement-click:614", "replacement-move:615", "replacement-up:615",
            "replacement-click:615"), events);
        router.close();
        root.close();
    }

    @Test
    void cancelAllContinuesAfterThrowingExitThatCreatesReplacementStates() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 140, 40))
            .setHitTestEnabled(false);
        UiElement oldPress = new UiElement().setBounds(new Bounds2(0, 0, 25, 30));
        UiElement oldCapture = new UiElement().setBounds(new Bounds2(30, 0, 50, 30));
        UiElement replacementPress = new UiElement().setBounds(new Bounds2(60, 0, 85, 30));
        UiElement replacementCapture = new UiElement().setBounds(new Bounds2(100, 0, 130, 30));
        root.addChild(oldPress).addChild(oldCapture).addChild(replacementPress)
            .addChild(replacementCapture);
        List<String> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter();
        IllegalStateException callbackFailure = new IllegalStateException("exit callback failed");
        boolean[] reentered = {false};

        oldPress.addEventListener(UiEventType.POINTER_EXIT, false, event -> {
            int pointerId = ((PointerEventData) event.payload()).pointerId();
            events.add("old-exit:" + pointerId);
            if (pointerId == 616 && !reentered[0]) {
                reentered[0] = true;
                for (int replacementId : List.of(616, 617)) {
                    router.press(root, PointerEventData.button(replacementId, 70, 10,
                        PointerButton.PRIMARY));
                    assertTrue(router.capturePointer(replacementId, replacementCapture));
                }
                throw callbackFailure;
            }
        });
        oldPress.addEventListener(UiEventType.POINTER_CANCEL, false, event ->
            events.add("old-press-cancel:" + ((PointerEventData) event.payload()).pointerId()));
        oldCapture.addEventListener(UiEventType.POINTER_CANCEL, false, event ->
            events.add("old-capture-cancel:" + ((PointerEventData) event.payload()).pointerId()));
        replacementCapture.addEventListener(UiEventType.POINTER_MOVE, false, event ->
            events.add("replacement-move:" + ((PointerEventData) event.payload()).pointerId()));
        replacementCapture.addEventListener(UiEventType.POINTER_UP, false, event ->
            events.add("replacement-up:" + ((PointerEventData) event.payload()).pointerId()));
        replacementPress.addEventListener(UiEventType.CLICK, false, event ->
            events.add("replacement-click:" + ((PointerEventData) event.payload()).pointerId()));

        for (int pointerId : List.of(616, 617)) {
            router.press(root, PointerEventData.button(pointerId, 10, 10, PointerButton.PRIMARY));
            assertTrue(router.capturePointer(pointerId, oldCapture));
            router.move(root, PointerEventData.position(pointerId, 10, 10));
        }

        IllegalStateException failure = assertThrows(IllegalStateException.class,
            router::cancelAll);
        assertSame(callbackFailure, failure);
        assertEquals(List.of("old-exit:616", "old-press-cancel:616",
            "old-capture-cancel:616", "old-exit:617", "old-press-cancel:617",
            "old-capture-cancel:617"), events,
            "an exit failure must not prevent cancellation of the old snapshot");

        for (int pointerId : List.of(616, 617)) {
            router.move(root, PointerEventData.position(pointerId, 70, 10));
            router.release(root, PointerEventData.button(pointerId, 70, 10, PointerButton.PRIMARY));
        }
        assertEquals(List.of("old-exit:616", "old-press-cancel:616",
            "old-capture-cancel:616", "old-exit:617", "old-press-cancel:617",
            "old-capture-cancel:617", "replacement-move:616", "replacement-up:616",
            "replacement-click:616", "replacement-move:617", "replacement-up:617",
            "replacement-click:617"), events);
        router.close();
        root.close();
    }

    @Test
    void closeIsIdempotentDuringCallbacksAndRejectsReentrantInput() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 40))
            .setHitTestEnabled(false);
        UiElement pressed = new UiElement().setBounds(new Bounds2(0, 0, 35, 30));
        UiElement capture = new UiElement().setBounds(new Bounds2(50, 0, 85, 30));
        root.addChild(pressed).addChild(capture);
        List<String> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter();
        IllegalStateException callbackFailure = new IllegalStateException("close exit failed");

        pressed.addEventListener(UiEventType.POINTER_EXIT, false, event -> {
            int pointerId = ((PointerEventData) event.payload()).pointerId();
            events.add("exit:" + pointerId);
            if (pointerId == 618) {
                router.close();
                assertThrows(IllegalStateException.class,
                    () -> router.move(root, PointerEventData.position(618, 10, 10)),
                    "input must be rejected as soon as close begins");
                throw callbackFailure;
            }
        });
        pressed.addEventListener(UiEventType.POINTER_CANCEL, false, event ->
            events.add("press-cancel:" + ((PointerEventData) event.payload()).pointerId()));
        capture.addEventListener(UiEventType.POINTER_CANCEL, false, event ->
            events.add("capture-cancel:" + ((PointerEventData) event.payload()).pointerId()));

        for (int pointerId : List.of(618, 619)) {
            router.press(root, PointerEventData.button(pointerId, 10, 10, PointerButton.PRIMARY));
            assertTrue(router.capturePointer(pointerId, capture));
            router.move(root, PointerEventData.position(pointerId, 10, 10));
        }

        IllegalStateException failure = assertThrows(IllegalStateException.class, router::close);
        assertSame(callbackFailure, failure);
        assertEquals(List.of("exit:618", "press-cancel:618", "capture-cancel:618",
            "exit:619", "press-cancel:619", "capture-cancel:619"), events,
            "close must finish the detached snapshot even when a callback fails");
        assertThrows(IllegalStateException.class, () -> router.cancel(618));
        assertThrows(IllegalStateException.class, () -> router.cancel(619));
        assertDoesNotThrow(router::close, "a repeated close must be a no-op");
        root.close();
    }

    @Test
    void rootSwitchDoesNotRecreatePointerStateWhenCancellationClosesRouter() {
        UiElement firstRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement firstTarget = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        firstRoot.addChild(firstTarget);
        UiElement secondRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement secondTarget = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        secondRoot.addChild(secondTarget);
        List<String> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter();
        firstTarget.addEventListener(UiEventType.POINTER_EXIT, false, event -> {
            events.add("first-exit");
            router.close();
        });
        firstTarget.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("first-cancel"));
        secondTarget.addEventListener(UiEventType.POINTER_ENTER, false,
            event -> events.add("second-enter"));

        router.move(firstRoot, PointerEventData.position(705, 10, 10));
        assertThrows(IllegalStateException.class,
            () -> router.move(secondRoot, PointerEventData.position(705, 10, 10)),
            "the suspended root switch must observe the reentrant close");
        assertThrows(IllegalStateException.class,
            () -> router.move(secondRoot, PointerEventData.position(705, 10, 10)),
            "subsequent input must remain rejected");
        assertEquals(List.of("first-exit"), events,
            "the old hover is retired, but the requested root must never receive ENTER");

        firstRoot.close();
        secondRoot.close();
    }

    @Test
    void rootSwitchRevalidatesRequestedRootAfterCancellationCallbacks() {
        UiElement firstRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement firstTarget = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        firstRoot.addChild(firstTarget);
        UiElement secondRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement secondTarget = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        secondRoot.addChild(secondTarget);
        List<String> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter();
        firstTarget.addEventListener(UiEventType.POINTER_EXIT, false, event -> {
            events.add("first-exit");
            secondRoot.close();
        });
        firstTarget.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("first-cancel"));
        secondTarget.addEventListener(UiEventType.POINTER_ENTER, false,
            event -> events.add("second-enter"));

        router.move(firstRoot, PointerEventData.position(706, 10, 10));
        assertThrows(IllegalArgumentException.class,
            () -> router.move(secondRoot, PointerEventData.position(706, 10, 10)),
            "the requested root may be disposed by a cancellation callback");
        assertEquals(List.of("first-exit"), events,
            "a disposed root must not receive a newly-created pointer state");

        router.close();
        firstRoot.close();
    }

    @Test
    void hoverExitCallbackDisposingRootPreventsStaleTargetDelivery() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 40))
            .setHitTestEnabled(false);
        UiElement first = new UiElement().setBounds(new Bounds2(0, 0, 35, 30));
        UiElement next = new UiElement().setBounds(new Bounds2(50, 0, 85, 30));
        root.addChild(first).addChild(next);
        List<String> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter();
        first.addEventListener(UiEventType.POINTER_EXIT, false, event -> {
            events.add("first-exit");
            root.close();
        });
        next.addEventListener(UiEventType.POINTER_ENTER, false, event -> events.add("next-enter"));
        next.addEventListener(UiEventType.POINTER_MOVE, false, event -> events.add("next-move"));

        router.move(root, PointerEventData.position(707, 10, 10));
        assertTrue(router.move(root, PointerEventData.position(707, 60, 10)).isEmpty());
        assertEquals(List.of("first-exit"), events,
            "a disposed root must not publish ENTER or deliver MOVE to the preselected target");

        router.close();
    }

    @Test
    void hoverEnterCallbackInvalidatingTargetRetiresHoverBeforeMoveDelivery() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 40))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 80, 30));
        root.addChild(target);
        List<UiEventType> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter();
        target.addEventListener(UiEventType.POINTER_ENTER, false, event -> {
            events.add(event.type());
            target.setEnabled(false);
        });
        target.addEventListener(UiEventType.POINTER_EXIT, false,
            event -> events.add(event.type()));
        target.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> events.add(event.type()));

        assertTrue(router.move(root, PointerEventData.position(708, 10, 10)).isEmpty());
        assertEquals(List.of(UiEventType.POINTER_ENTER, UiEventType.POINTER_EXIT), events,
            "an ENTER callback that invalidates its target must not be followed by MOVE");

        router.close();
        root.close();
    }

    @Test
    void invalidPressCancellationThatDisposesRootStopsFurtherRouting() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 40))
            .setHitTestEnabled(false);
        UiElement first = new UiElement().setBounds(new Bounds2(0, 0, 35, 30));
        UiElement second = new UiElement().setBounds(new Bounds2(50, 0, 85, 30));
        root.addChild(first).addChild(second);
        List<String> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter();
        first.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("first-cancel");
            root.close();
        });
        second.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("second-cancel"));
        second.addEventListener(UiEventType.POINTER_ENTER, false,
            event -> events.add("second-enter"));
        second.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> events.add("second-move"));

        router.press(root, PointerEventData.button(709, 10, 10, PointerButton.PRIMARY));
        router.press(root, PointerEventData.button(709, 60, 10, PointerButton.SECONDARY));
        first.setEnabled(false);

        assertTrue(router.move(root, PointerEventData.position(709, 60, 10)).isEmpty());
        assertEquals(List.of("second-enter", "first-cancel"), events,
            "the second press enters before the first press is invalidated and disposes the root");

        router.close();
    }

    @Test
    void invalidatedEnterExitCallbackReenteringMoveSupersedesOuterTransition() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 120, 40))
            .setHitTestEnabled(false);
        UiElement invalidated = new UiElement().setBounds(new Bounds2(0, 0, 35, 30));
        UiElement replacement = new UiElement().setBounds(new Bounds2(50, 0, 85, 30));
        root.addChild(invalidated).addChild(replacement);
        List<String> events = new ArrayList<>();
        UiPointerRouter router = new UiPointerRouter();
        invalidated.addEventListener(UiEventType.POINTER_ENTER, false, event -> {
            events.add("invalid-enter");
            invalidated.setEnabled(false);
        });
        invalidated.addEventListener(UiEventType.POINTER_EXIT, false, event -> {
            events.add("invalid-exit");
            router.move(root, PointerEventData.position(710, 60, 10));
        });
        replacement.addEventListener(UiEventType.POINTER_ENTER, false,
            event -> events.add("replacement-enter"));
        replacement.addEventListener(UiEventType.POINTER_MOVE, false,
            event -> events.add("replacement-move"));

        assertTrue(router.move(root, PointerEventData.position(710, 10, 10)).isEmpty());
        assertEquals(List.of("invalid-enter", "invalid-exit",
            "replacement-enter", "replacement-move"), events,
            "the nested move owns the newer hover generation; the outer move must stop");

        router.close();
        root.close();
    }

    @Test
    void firstButtonDragStartReplacingLaterPressDefersReplacementUntilNextSample() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 120, 50))
            .setHitTestEnabled(false);
        UiElement primary = new UiElement().setBounds(new Bounds2(0, 0, 35, 40));
        UiElement secondary = new UiElement().setBounds(new Bounds2(50, 0, 100, 40));
        root.addChild(primary).addChild(secondary);
        List<String> events = new ArrayList<>();
        try (UiPointerRouter router = new UiPointerRouter()) {
            boolean[] replaced = {false};
            primary.addEventListener(UiEventType.DRAG_START, false, event -> {
                events.add("primary-drag-start");
                if (!replaced[0]) {
                    replaced[0] = true;
                    router.press(root, PointerEventData.button(720, 60, 10,
                        PointerButton.SECONDARY));
                }
            });
            secondary.addEventListener(UiEventType.POINTER_CANCEL, false,
                event -> events.add("secondary-old-cancel"));
            secondary.addEventListener(UiEventType.DRAG_START, false,
                event -> events.add("secondary-drag-start"));
            secondary.addEventListener(UiEventType.DRAG_MOVE, false,
                event -> events.add("secondary-drag-move"));

            router.press(root, PointerEventData.button(720, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(720, 60, 10, PointerButton.SECONDARY));
            router.move(root, PointerEventData.position(720, 30, 10));

            assertEquals(List.of("primary-drag-start", "secondary-old-cancel"), events,
                "the replacement secondary press must not consume the already-running sample");

            router.move(root, PointerEventData.position(720, 90, 10));
        }
        assertEquals(List.of("primary-drag-start", "secondary-old-cancel",
            "secondary-drag-start", "secondary-drag-move", "secondary-old-cancel"), events,
            "closing the router cancels the still-held replacement press");
        root.close();
    }

    @Test
    void firstButtonDragMoveReplacingLaterPressDefersReplacementUntilNextSample() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 120, 50))
            .setHitTestEnabled(false);
        UiElement primary = new UiElement().setBounds(new Bounds2(0, 0, 35, 40));
        UiElement secondary = new UiElement().setBounds(new Bounds2(50, 0, 100, 40));
        root.addChild(primary).addChild(secondary);
        List<String> events = new ArrayList<>();
        try (UiPointerRouter router = new UiPointerRouter()) {
            boolean[] replaced = {false};
            primary.addEventListener(UiEventType.DRAG_MOVE, false, event -> {
                events.add("primary-drag-move");
                if (!replaced[0]) {
                    replaced[0] = true;
                    router.press(root, PointerEventData.button(721, 60, 10,
                        PointerButton.SECONDARY));
                }
            });
            secondary.addEventListener(UiEventType.POINTER_CANCEL, false,
                event -> events.add("secondary-old-cancel"));
            secondary.addEventListener(UiEventType.DRAG_START, false,
                event -> events.add("secondary-drag-start"));
            secondary.addEventListener(UiEventType.DRAG_MOVE, false,
                event -> events.add("secondary-drag-move"));

            router.press(root, PointerEventData.button(721, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(721, 60, 10, PointerButton.SECONDARY));
            router.move(root, PointerEventData.position(721, 30, 10));

            assertEquals(List.of("primary-drag-move", "secondary-old-cancel"), events,
                "the replacement secondary press must not consume the already-running sample");

            router.move(root, PointerEventData.position(721, 90, 10));
        }
        assertEquals(List.of("primary-drag-move", "secondary-old-cancel", "primary-drag-move",
            "secondary-drag-start", "secondary-drag-move", "secondary-old-cancel"), events,
            "closing the router cancels the still-held replacement press");
        root.close();
    }

    @Test
    void dragStartCaptureReplacementRoutesRemainingButtonsToNewCapture() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 160, 50))
            .setHitTestEnabled(false);
        UiElement primary = new UiElement().setBounds(new Bounds2(0, 0, 35, 40));
        UiElement secondary = new UiElement().setBounds(new Bounds2(45, 0, 80, 40));
        UiElement oldCapture = new UiElement().setBounds(new Bounds2(85, 0, 115, 40));
        UiElement newCapture = new UiElement().setBounds(new Bounds2(120, 0, 155, 40));
        root.addChild(primary).addChild(secondary).addChild(oldCapture).addChild(newCapture);
        List<String> events = new ArrayList<>();
        try (UiPointerRouter router = new UiPointerRouter()) {
            oldCapture.addEventListener(UiEventType.DRAG_START, false, event -> {
                PointerEventData data = (PointerEventData) event.payload();
                events.add("old-start:" + data.button());
                if (data.button() == PointerButton.PRIMARY) {
                    assertTrue(router.releasePointerCapture(data.pointerId()));
                    assertTrue(router.capturePointer(data.pointerId(), newCapture));
                }
            });
            oldCapture.addEventListener(UiEventType.DRAG_MOVE, false, event ->
                events.add("old-move:" + ((PointerEventData) event.payload()).button()));
            newCapture.addEventListener(UiEventType.DRAG_START, false, event ->
                events.add("new-start:" + ((PointerEventData) event.payload()).button()));
            newCapture.addEventListener(UiEventType.DRAG_MOVE, false, event ->
                events.add("new-move:" + ((PointerEventData) event.payload()).button()));

            router.press(root, PointerEventData.button(722, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(722, 55, 10, PointerButton.SECONDARY));
            assertTrue(router.capturePointer(722, oldCapture));
            router.move(root, PointerEventData.position(722, 30, 10));

            assertEquals(List.of("old-start:PRIMARY", "new-move:PRIMARY",
                "new-start:SECONDARY", "new-move:SECONDARY"), events,
                "a capture replacement in DRAG_START must affect later drag notifications in the same sample");
        }
        root.close();
    }

    @Test
    void dragMoveCaptureReplacementRoutesLaterButtonsToNewCapture() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 160, 50))
            .setHitTestEnabled(false);
        UiElement primary = new UiElement().setBounds(new Bounds2(0, 0, 35, 40));
        UiElement secondary = new UiElement().setBounds(new Bounds2(45, 0, 80, 40));
        UiElement oldCapture = new UiElement().setBounds(new Bounds2(85, 0, 115, 40));
        UiElement newCapture = new UiElement().setBounds(new Bounds2(120, 0, 155, 40));
        root.addChild(primary).addChild(secondary).addChild(oldCapture).addChild(newCapture);
        List<String> events = new ArrayList<>();
        try (UiPointerRouter router = new UiPointerRouter()) {
            boolean[] replaced = {false};
            oldCapture.addEventListener(UiEventType.DRAG_START, false, event ->
                events.add("old-start:" + ((PointerEventData) event.payload()).button()));
            oldCapture.addEventListener(UiEventType.DRAG_MOVE, false, event -> {
                PointerEventData data = (PointerEventData) event.payload();
                events.add("old-move:" + data.button());
                if (data.button() == PointerButton.PRIMARY && !replaced[0]) {
                    replaced[0] = true;
                    assertTrue(router.releasePointerCapture(data.pointerId()));
                    assertTrue(router.capturePointer(data.pointerId(), newCapture));
                }
            });
            newCapture.addEventListener(UiEventType.DRAG_START, false, event ->
                events.add("new-start:" + ((PointerEventData) event.payload()).button()));
            newCapture.addEventListener(UiEventType.DRAG_MOVE, false, event ->
                events.add("new-move:" + ((PointerEventData) event.payload()).button()));

            router.press(root, PointerEventData.button(723, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(723, 55, 10, PointerButton.SECONDARY));
            assertTrue(router.capturePointer(723, oldCapture));
            router.move(root, PointerEventData.position(723, 30, 10));

            assertEquals(List.of("old-start:PRIMARY", "old-move:PRIMARY",
                "new-start:SECONDARY", "new-move:SECONDARY"), events,
                "a capture replacement in DRAG_MOVE must be observed by later buttons in the same sample");
        }
        root.close();
    }


    @Test
    void invalidatedCaptureDuringDragStartFallsBackForRemainingButtons() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 160, 50))
            .setHitTestEnabled(false);
        UiElement primary = new UiElement().setBounds(new Bounds2(0, 0, 35, 40));
        UiElement secondary = new UiElement().setBounds(new Bounds2(45, 0, 80, 40));
        UiElement capture = new UiElement().setBounds(new Bounds2(85, 0, 115, 40));
        root.addChild(primary).addChild(secondary).addChild(capture);
        List<String> events = new ArrayList<>();
        try (UiPointerRouter router = new UiPointerRouter()) {
            capture.addEventListener(UiEventType.DRAG_START, false, event -> {
                PointerEventData data = (PointerEventData) event.payload();
                events.add("capture-start:" + data.button());
                if (data.button() == PointerButton.PRIMARY) capture.setEnabled(false);
            });
            capture.addEventListener(UiEventType.POINTER_CANCEL, false,
                event -> events.add("capture-cancel"));
            primary.addEventListener(UiEventType.DRAG_MOVE, false, event ->
                events.add("primary-move"));
            secondary.addEventListener(UiEventType.DRAG_START, false, event ->
                events.add("secondary-start"));
            secondary.addEventListener(UiEventType.DRAG_MOVE, false, event ->
                events.add("secondary-move"));

            router.press(root, PointerEventData.button(724, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(724, 55, 10, PointerButton.SECONDARY));
            assertTrue(router.capturePointer(724, capture));
            router.move(root, PointerEventData.position(724, 30, 10));

            assertEquals(List.of("capture-start:PRIMARY", "capture-cancel",
                "primary-move", "secondary-start", "secondary-move"), events,
                "an invalidated pointer-wide capture must be canceled before later buttons use their own press targets");
        }
        root.close();
    }

    @Test
    void throwingDragStartRetiresOnlyFailingPressAndPreservesOtherButtons() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 120, 50))
            .setHitTestEnabled(false);
        UiElement primary = new UiElement().setBounds(new Bounds2(0, 0, 35, 40));
        UiElement secondary = new UiElement().setBounds(new Bounds2(45, 0, 100, 40));
        root.addChild(primary).addChild(secondary);
        List<String> events = new ArrayList<>();
        IllegalStateException failure = new IllegalStateException("drag start failed");
        try (UiPointerRouter router = new UiPointerRouter()) {
            primary.addEventListener(UiEventType.DRAG_START, false, event -> {
                events.add("primary-start");
                throw failure;
            });
            primary.addEventListener(UiEventType.POINTER_UP, false, event ->
                events.add("primary-up"));
            secondary.addEventListener(UiEventType.DRAG_START, false, event ->
                events.add("secondary-start"));
            secondary.addEventListener(UiEventType.DRAG_MOVE, false, event ->
                events.add("secondary-move"));

            router.press(root, PointerEventData.button(725, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(725, 55, 10, PointerButton.SECONDARY));
            assertSame(failure, assertThrows(IllegalStateException.class,
                () -> router.move(root, PointerEventData.position(725, 30, 10))));

            router.move(root, PointerEventData.position(725, 90, 10));
            assertEquals(List.of("primary-start", "secondary-start", "secondary-move"), events,
                "the failed button must be retired while the untouched button remains routable");
            router.release(root, PointerEventData.button(725, 90, 10, PointerButton.PRIMARY));
            assertFalse(events.contains("primary-up"),
                "the failed drag press must not later receive a stale POINTER_UP");
        }
        root.close();
    }


    @Test
    void throwingDragMovePreservesEstablishedPressForLaterSamplesAndRelease() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 40))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 80, 35));
        root.addChild(target);
        List<String> events = new ArrayList<>();
        IllegalStateException failure = new IllegalStateException("drag move failed");
        try (UiPointerRouter router = new UiPointerRouter()) {
            boolean[] throwOnce = {true};
            target.addEventListener(UiEventType.DRAG_START, false,
                event -> events.add("drag-start"));
            target.addEventListener(UiEventType.DRAG_MOVE, false, event -> {
                events.add("drag-move");
                if (throwOnce[0]) {
                    throwOnce[0] = false;
                    throw failure;
                }
            });
            target.addEventListener(UiEventType.POINTER_UP, false,
                event -> events.add("pointer-up"));
            target.addEventListener(UiEventType.DRAG_END, false,
                event -> events.add("drag-end"));

            router.press(root, PointerEventData.button(726, 10, 10, PointerButton.PRIMARY));
            assertSame(failure, assertThrows(IllegalStateException.class,
                () -> router.move(root, PointerEventData.position(726, 30, 10))));

            router.move(root, PointerEventData.position(726, 40, 10));
            router.release(root, PointerEventData.button(726, 40, 10, PointerButton.PRIMARY));

            assertEquals(List.of("drag-start", "drag-move", "drag-move",
                "pointer-up", "drag-end"), events,
                "a failed DRAG_MOVE notification must propagate without corrupting the established press lifecycle");
        }
        root.close();
    }


    @Test
    void pointerUpCallbackCannotReenterReleaseForTheSamePress() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 120, 40))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 35, 35));
        UiElement other = new UiElement().setBounds(new Bounds2(50, 0, 85, 35));
        root.addChild(target).addChild(other);
        List<UiEventType> events = new ArrayList<>();
        try (UiPointerRouter router = new UiPointerRouter()) {
            target.addEventListener(UiEventType.POINTER_UP, false, event -> {
                events.add(event.type());
                router.release(root, PointerEventData.button(727, 60, 10, PointerButton.PRIMARY));
            });
            target.addEventListener(UiEventType.CLICK, false,
                event -> events.add(event.type()));
            other.addEventListener(UiEventType.POINTER_ENTER, false,
                event -> events.add(event.type()));
            other.addEventListener(UiEventType.POINTER_EXIT, false,
                event -> events.add(event.type()));

            router.press(root, PointerEventData.button(727, 10, 10, PointerButton.PRIMARY));
            router.release(root, PointerEventData.button(727, 10, 10, PointerButton.PRIMARY));

            assertEquals(List.of(UiEventType.POINTER_UP, UiEventType.CLICK), events,
                "a nested release must not dispatch duplicate terminal events or mutate hover state");
        }
        root.close();
    }


    @Test
    void releasingMultipleButtonsInEitherOrderKeepsCaptureUntilLastPressEnds() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 140, 50))
            .setHitTestEnabled(false);
        UiElement primary = new UiElement().setBounds(new Bounds2(0, 0, 35, 40));
        UiElement secondary = new UiElement().setBounds(new Bounds2(45, 0, 80, 40));
        UiElement capture = new UiElement().setBounds(new Bounds2(90, 0, 125, 40));
        root.addChild(primary).addChild(secondary).addChild(capture);
        List<String> events = new ArrayList<>();
        try (UiPointerRouter router = new UiPointerRouter()) {
            capture.addEventListener(UiEventType.POINTER_UP, false, event -> {
                PointerEventData data = (PointerEventData) event.payload();
                events.add("capture-up:" + data.button());
            });
            primary.addEventListener(UiEventType.CLICK, false, event -> events.add("primary-click"));
            secondary.addEventListener(UiEventType.CLICK, false, event -> events.add("secondary-click"));

            router.press(root, PointerEventData.button(728, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(728, 55, 10, PointerButton.SECONDARY));
            assertTrue(router.capturePointer(728, capture));

            router.release(root, PointerEventData.button(728, 55, 10, PointerButton.SECONDARY));
            assertTrue(router.releasePointerCapture(728),
                "capture must remain active while the primary press is still held");
            assertTrue(router.capturePointer(728, capture));
            router.release(root, PointerEventData.button(728, 10, 10, PointerButton.PRIMARY));

            assertEquals(List.of("capture-up:SECONDARY", "secondary-click",
                "capture-up:PRIMARY", "primary-click"), events);
            assertFalse(router.releasePointerCapture(728),
                "the last completed press must retire pointer capture");

            router.press(root, PointerEventData.button(730, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(730, 55, 10, PointerButton.SECONDARY));
            assertTrue(router.capturePointer(730, capture));
            router.release(root, PointerEventData.button(730, 10, 10, PointerButton.PRIMARY));
            assertTrue(router.releasePointerCapture(730),
                "capture must also survive when the primary button is released first");
            assertTrue(router.capturePointer(730, capture));
            router.release(root, PointerEventData.button(730, 55, 10, PointerButton.SECONDARY));
            assertFalse(router.releasePointerCapture(730));
            assertEquals(List.of("capture-up:SECONDARY", "secondary-click",
                "capture-up:PRIMARY", "primary-click",
                "capture-up:PRIMARY", "primary-click",
                "capture-up:SECONDARY", "secondary-click"), events);
        }
        root.close();
    }

    @Test
    void pointerUpCaptureReplacementRoutesDragEndToReplacementCapture() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 160, 50))
            .setHitTestEnabled(false);
        UiElement primary = new UiElement().setBounds(new Bounds2(0, 0, 35, 40));
        UiElement secondary = new UiElement().setBounds(new Bounds2(45, 0, 80, 40));
        UiElement oldCapture = new UiElement().setBounds(new Bounds2(85, 0, 115, 40));
        UiElement newCapture = new UiElement().setBounds(new Bounds2(120, 0, 155, 40));
        root.addChild(primary).addChild(secondary).addChild(oldCapture).addChild(newCapture);
        List<String> events = new ArrayList<>();
        try (UiPointerRouter router = new UiPointerRouter()) {
            oldCapture.addEventListener(UiEventType.POINTER_UP, false, event -> {
                PointerEventData data = (PointerEventData) event.payload();
                events.add("old-up:" + data.button());
                if (data.button() == PointerButton.PRIMARY) {
                    assertTrue(router.releasePointerCapture(data.pointerId()));
                    assertTrue(router.capturePointer(data.pointerId(), newCapture));
                }
            });
            oldCapture.addEventListener(UiEventType.DRAG_START, false, event ->
                events.add("old-start:" + ((PointerEventData) event.payload()).button()));
            newCapture.addEventListener(UiEventType.DRAG_END, false, event ->
                events.add("new-end:" + ((PointerEventData) event.payload()).button()));

            router.press(root, PointerEventData.button(729, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(729, 55, 10, PointerButton.SECONDARY));
            assertTrue(router.capturePointer(729, oldCapture));
            router.move(root, PointerEventData.position(729, 30, 10));
            events.clear();

            router.release(root, PointerEventData.button(729, 30, 10, PointerButton.PRIMARY));

            assertEquals(List.of("old-up:PRIMARY", "new-end:PRIMARY"), events,
                "the capture installed by POINTER_UP must own the subsequent DRAG_END");
            assertTrue(router.releasePointerCapture(729),
                "the secondary press must keep the replacement capture alive");
        }
        root.close();
    }


    @Test
    void dragEndCanRepressSameButtonAndAcquireCaptureEvenWhenCallbackThrows() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 140, 50))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 35, 40));
        UiElement capture = new UiElement().setBounds(new Bounds2(90, 0, 125, 40));
        root.addChild(target).addChild(capture);
        List<String> events = new ArrayList<>();
        IllegalStateException failure = new IllegalStateException("drag end failed");
        try (UiPointerRouter router = new UiPointerRouter()) {
            boolean[] replaced = {false};
            target.addEventListener(UiEventType.DRAG_START, false,
                event -> events.add("drag-start"));
            target.addEventListener(UiEventType.POINTER_UP, false,
                event -> events.add("pointer-up"));
            target.addEventListener(UiEventType.DRAG_END, false, event -> {
                events.add("drag-end");
                if (!replaced[0]) {
                    replaced[0] = true;
                    router.press(root, PointerEventData.button(731, 10, 10, PointerButton.PRIMARY));
                    assertTrue(router.capturePointer(731, capture));
                    throw failure;
                }
            });
            capture.addEventListener(UiEventType.POINTER_UP, false,
                event -> events.add("capture-up"));
            target.addEventListener(UiEventType.CLICK, false,
                event -> events.add("replacement-click"));

            router.press(root, PointerEventData.button(731, 10, 10, PointerButton.PRIMARY));
            router.move(root, PointerEventData.position(731, 30, 10));
            assertSame(failure, assertThrows(IllegalStateException.class,
                () -> router.release(root,
                    PointerEventData.button(731, 30, 10, PointerButton.PRIMARY))));

            assertTrue(router.releasePointerCapture(731),
                "the capture acquired by the reentrant press must survive the stale outer release");
            assertEquals(List.of("drag-start", "pointer-up", "drag-end"), events);

            assertTrue(router.capturePointer(731, capture));
            router.release(root, PointerEventData.button(731, 10, 10, PointerButton.PRIMARY));
            assertEquals(List.of("drag-start", "pointer-up", "drag-end",
                "capture-up", "replacement-click"), events,
                "the replacement press must remain live and complete its own release lifecycle");
        }
        root.close();
    }

    @Test
    void dragEndReplacementCaptureSurvivesWhileAnotherButtonRemainsHeld() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 180, 50))
            .setHitTestEnabled(false);
        UiElement primary = new UiElement().setBounds(new Bounds2(0, 0, 35, 40));
        UiElement secondary = new UiElement().setBounds(new Bounds2(45, 0, 80, 40));
        UiElement oldCapture = new UiElement().setBounds(new Bounds2(90, 0, 120, 40));
        UiElement newCapture = new UiElement().setBounds(new Bounds2(135, 0, 170, 40));
        root.addChild(primary).addChild(secondary).addChild(oldCapture).addChild(newCapture);
        List<String> events = new ArrayList<>();
        try (UiPointerRouter router = new UiPointerRouter()) {
            boolean[] replaced = {false};
            oldCapture.addEventListener(UiEventType.POINTER_UP, false, event ->
                events.add("old-up:" + ((PointerEventData) event.payload()).button()));
            oldCapture.addEventListener(UiEventType.DRAG_END, false, event -> {
                PointerEventData data = (PointerEventData) event.payload();
                events.add("old-end:" + data.button());
                if (data.button() == PointerButton.PRIMARY && !replaced[0]) {
                    replaced[0] = true;
                    assertTrue(router.releasePointerCapture(data.pointerId()));
                    router.press(root, PointerEventData.button(data.pointerId(), 10, 10,
                        PointerButton.PRIMARY));
                    assertTrue(router.capturePointer(data.pointerId(), newCapture));
                }
            });
            newCapture.addEventListener(UiEventType.POINTER_UP, false, event ->
                events.add("new-up:" + ((PointerEventData) event.payload()).button()));
            newCapture.addEventListener(UiEventType.DRAG_END, false, event ->
                events.add("new-end:" + ((PointerEventData) event.payload()).button()));

            router.press(root, PointerEventData.button(732, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(732, 55, 10, PointerButton.SECONDARY));
            assertTrue(router.capturePointer(732, oldCapture));
            router.move(root, PointerEventData.position(732, 30, 10));
            events.clear();

            router.release(root, PointerEventData.button(732, 30, 10, PointerButton.PRIMARY));
            assertEquals(List.of("old-up:PRIMARY", "old-end:PRIMARY"), events);
            assertTrue(router.capturePointer(732, newCapture),
                "the replacement capture must remain active for the reentrant primary press and held secondary press");

            router.move(root, PointerEventData.position(732, 60, 10));
            router.release(root, PointerEventData.button(732, 60, 10, PointerButton.SECONDARY));
            router.release(root, PointerEventData.button(732, 10, 10, PointerButton.PRIMARY));

            assertEquals(List.of("old-up:PRIMARY", "old-end:PRIMARY",
                "new-up:SECONDARY", "new-end:SECONDARY",
                "new-up:PRIMARY", "new-end:PRIMARY"), events,
                "the replacement capture must survive both stale outer cleanup and the other button's release");
        }
        root.close();
    }


    @Test
    void pointerUpCallbackCanReplaceSameButtonPressWithoutStaleTerminalEvents() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 40))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 40, 35));
        root.addChild(target);
        List<String> events = new ArrayList<>();
        try (UiPointerRouter router = new UiPointerRouter()) {
            boolean[] replaced = {false};
            target.addEventListener(UiEventType.POINTER_UP, false, event -> {
                events.add("pointer-up");
                if (!replaced[0]) {
                    replaced[0] = true;
                    router.press(root, PointerEventData.button(733, 10, 10, PointerButton.PRIMARY));
                }
            });
            target.addEventListener(UiEventType.POINTER_CANCEL, false,
                event -> events.add("pointer-cancel"));
            target.addEventListener(UiEventType.CLICK, false,
                event -> events.add("click"));

            router.press(root, PointerEventData.button(733, 10, 10, PointerButton.PRIMARY));
            router.release(root, PointerEventData.button(733, 10, 10, PointerButton.PRIMARY));
            assertEquals(List.of("pointer-up", "pointer-cancel"), events,
                "replacing a press during UP must retire the old press without emitting its stale CLICK");

            router.release(root, PointerEventData.button(733, 10, 10, PointerButton.PRIMARY));
            assertEquals(List.of("pointer-up", "pointer-cancel", "pointer-up", "click"),
                events, "the reentrant replacement press must complete independently");
        }
        root.close();
    }


    @Test
    void clickCallbackCanRepressAndCaptureBeforeThrowingWithoutStaleCleanup() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 140, 50))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement capture = new UiElement().setBounds(new Bounds2(90, 0, 125, 40));
        root.addChild(target).addChild(capture);
        List<String> events = new ArrayList<>();
        IllegalStateException failure = new IllegalStateException("click callback failed");
        try (UiPointerRouter router = new UiPointerRouter()) {
            boolean[] replaced = {false};
            target.addEventListener(UiEventType.POINTER_UP, false,
                event -> events.add("target-up"));
            target.addEventListener(UiEventType.CLICK, false, event -> {
                events.add("target-click");
                if (!replaced[0]) {
                    replaced[0] = true;
                    router.press(root, PointerEventData.button(734, 10, 10, PointerButton.PRIMARY));
                    assertTrue(router.capturePointer(734, capture));
                    throw failure;
                }
            });
            capture.addEventListener(UiEventType.POINTER_UP, false,
                event -> events.add("capture-up"));

            router.press(root, PointerEventData.button(734, 10, 10, PointerButton.PRIMARY));
            assertSame(failure, assertThrows(IllegalStateException.class,
                () -> router.release(root,
                    PointerEventData.button(734, 10, 10, PointerButton.PRIMARY))));

            assertTrue(router.releasePointerCapture(734),
                "the capture installed by CLICK must survive the completed outer release");
            assertEquals(List.of("target-up", "target-click"), events);

            router.release(root, PointerEventData.button(734, 10, 10, PointerButton.PRIMARY));
            assertEquals(List.of("target-up", "target-click", "target-up", "target-click"),
                events, "the reentrant press must complete a separate release after capture was explicitly released");
        }
        root.close();
    }

    @Test
    void clickCallbackCanReenterReleaseForItsReplacementPress() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 140, 50))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement capture = new UiElement().setBounds(new Bounds2(90, 0, 125, 40));
        root.addChild(target).addChild(capture);
        List<String> events = new ArrayList<>();
        try (UiPointerRouter router = new UiPointerRouter()) {
            boolean[] replaced = {false};
            target.addEventListener(UiEventType.CLICK, false, event -> {
                events.add("target-click");
                if (!replaced[0]) {
                    replaced[0] = true;
                    router.press(root, PointerEventData.button(735, 10, 10, PointerButton.PRIMARY));
                    assertTrue(router.capturePointer(735, capture));
                    router.release(root, PointerEventData.button(735, 10, 10, PointerButton.PRIMARY));
                }
            });
            capture.addEventListener(UiEventType.POINTER_UP, false,
                event -> events.add("capture-up"));

            router.press(root, PointerEventData.button(735, 10, 10, PointerButton.PRIMARY));
            router.release(root, PointerEventData.button(735, 10, 10, PointerButton.PRIMARY));

            assertEquals(List.of("target-click", "capture-up", "target-click"), events,
                "a CLICK callback may synchronously complete a new press without stale outer cleanup");
            assertFalse(router.releasePointerCapture(735),
                "the nested release must retire capture after its replacement press completes");
        }
        root.close();
    }


    @Test
    void idlePointerStatesArePrunedAfterHoverExitAndTerminalInput() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        root.addChild(target);
        List<String> events = new ArrayList<>();
        target.addEventListener(UiEventType.POINTER_ENTER, false,
            event -> events.add("enter"));
        target.addEventListener(UiEventType.POINTER_EXIT, false,
            event -> events.add("exit"));
        try (UiPointerRouter router = new UiPointerRouter()) {
            router.move(root, PointerEventData.position(900, 10, 10));
            assertEquals(1, router.trackedPointerCount(),
                "a hovered pointer must remain tracked to receive its eventual EXIT");
            router.move(root, PointerEventData.position(900, 80, 80));
            assertEquals(0, router.trackedPointerCount(),
                "a pointer with no hover, presses, or capture must be removed");

            router.press(root, PointerEventData.button(901, 80, 80, PointerButton.PRIMARY));
            assertEquals(1, router.trackedPointerCount(),
                "a held button remains tracked even when pressed outside the UI");
            router.release(root, PointerEventData.button(901, 80, 80, PointerButton.PRIMARY));
            assertEquals(0, router.trackedPointerCount(),
                "releasing the last outside-UI press must remove the idle state");

            router.scroll(root, PointerEventData.scroll(902, 80, 80, 0, 1));
            assertEquals(0, router.trackedPointerCount(),
                "a scroll sample outside the UI must not leave an empty pointer state");
        }
        assertEquals(List.of("enter", "exit"), events);
        root.close();
    }


    @Test
    void throwingInvalidPressAndCaptureCancellationPrunesIdlePointerState() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement pressed = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement captured = new UiElement().setBounds(new Bounds2(40, 0, 80, 40));
        root.addChild(pressed);
        root.addChild(captured);
        int[] pressCancels = {0};
        int[] captureCancels = {0};
        pressed.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            pressCancels[0]++;
            throw new IllegalStateException("press cancellation failed");
        });
        captured.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            captureCancels[0]++;
            throw new IllegalArgumentException("capture cancellation failed");
        });

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(910, 10, 10, PointerButton.PRIMARY));
            assertTrue(router.capturePointer(910, captured));
            router.move(root, PointerEventData.position(910, 90, 90));
            pressed.setEnabled(false);
            captured.setEnabled(false);

            IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> router.move(root, PointerEventData.position(910, 90, 90)));
            assertEquals("press cancellation failed", failure.getMessage());
            assertEquals(1, failure.getSuppressed().length,
                "capture cancellation failure must be retained");
            assertEquals(1, pressCancels[0]);
            assertEquals(1, captureCancels[0]);
            assertEquals(0, router.trackedPointerCount(),
                "a failed final press/capture cancellation must not leak an idle pointer");
        }
        root.close();
    }

    @Test
    void throwingPointerExitPrunesTheLastHoverState() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        root.addChild(target);
        target.addEventListener(UiEventType.POINTER_EXIT, false,
            event -> { throw new IllegalStateException("exit failed"); });

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.move(root, PointerEventData.position(911, 10, 10));
            assertEquals(1, router.trackedPointerCount());
            assertThrows(IllegalStateException.class,
                () -> router.move(root, PointerEventData.position(911, 90, 90)));
            assertEquals(0, router.trackedPointerCount(),
                "EXIT clears hover before dispatch, so its throwing path must prune the idle state");
        }
        root.close();
    }


    @Test
    void throwingPointerDownAfterReentrantHoverExitPrunesIdlePointerState() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        root.addChild(target);
        try (UiPointerRouter router = new UiPointerRouter()) {
            target.addEventListener(UiEventType.POINTER_DOWN, false, event -> {
                router.move(root, PointerEventData.position(920, 90, 90));
                throw new IllegalStateException("down failed");
            });

            assertThrows(IllegalStateException.class,
                () -> router.press(root, PointerEventData.button(920, 10, 10, PointerButton.PRIMARY)));
            assertEquals(0, router.trackedPointerCount(),
                "the failed outer DOWN must prune its press after the callback has exited hover");
        }
        root.close();
    }

    @Test
    void throwingFocusCallbackAfterReentrantHoverExitPrunesIdlePointerState() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 40, 40))
            .setFocusable(true);
        root.addChild(target);
        IllegalStateException failure = new IllegalStateException("focus failed");
        UiPointerRouter[] routerRef = new UiPointerRouter[1];
        routerRef[0] = new UiPointerRouter(
            new UiHitTester(), new dev.chunkover.lanthanum.core.ui.event.UiEventDispatcher(),
            4.0, ignored -> {
                routerRef[0].move(root, PointerEventData.position(921, 90, 90));
                throw failure;
            }
        );
        try (UiPointerRouter router = routerRef[0]) {
            assertThrows(IllegalStateException.class,
                () -> router.press(root, PointerEventData.button(921, 10, 10, PointerButton.PRIMARY)));
            assertEquals(0, router.trackedPointerCount(),
                "the failed focus callback must not leave an idle pointer after its reentrant hover exit");
        }
        root.close();
    }


    @Test
    void throwingCaptureCancellationWhenReplacingLastPressDoesNotLeakIdleState() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement pressed = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement capture = new UiElement().setBounds(new Bounds2(40, 0, 80, 40));
        root.addChild(pressed).addChild(capture);
        capture.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> { throw new IllegalStateException("capture cancel failed"); });

        try (UiPointerRouter router = new UiPointerRouter()) {
            router.press(root, PointerEventData.button(922, 10, 10, PointerButton.PRIMARY));
            assertTrue(router.capturePointer(922, capture));
            router.move(root, PointerEventData.position(922, 90, 90));

            assertThrows(IllegalStateException.class,
                () -> router.press(root, PointerEventData.button(922, 90, 90, PointerButton.PRIMARY)));
            assertEquals(0, router.trackedPointerCount(),
                "the old press and capture are retired before the throwing capture callback");
        }
        root.close();
    }

    @Test
    void throwingExitAfterEnterInvalidatesTargetPrunesIdlePointerState() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        root.addChild(target);
        target.addEventListener(UiEventType.POINTER_ENTER, false,
            event -> target.setEnabled(false));
        target.addEventListener(UiEventType.POINTER_EXIT, false,
            event -> { throw new IllegalStateException("invalidated target exit failed"); });

        try (UiPointerRouter router = new UiPointerRouter()) {
            assertThrows(IllegalStateException.class,
                () -> router.move(root, PointerEventData.position(923, 10, 10)));
            assertEquals(0, router.trackedPointerCount(),
                "the follow-up EXIT retires the invalid hover even when its callback throws");
        }
        root.close();
    }



    @Test
    void switchingOnePointerRootDoesNotRetireAnotherPointerOnTheOldRoot() {
        UiElement oldRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement oldTarget = new UiElement().setBounds(new Bounds2(0, 0, 80, 80));
        oldRoot.addChild(oldTarget);
        UiElement newRoot = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement newTarget = new UiElement().setBounds(new Bounds2(0, 0, 80, 80));
        newRoot.addChild(newTarget);
        UiPointerRouter router = new UiPointerRouter();
        List<String> events = new ArrayList<>();
        oldTarget.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            int pointerId = ((PointerEventData) event.payload()).pointerId();
            events.add("cancel-old:" + pointerId);
            if (pointerId == 90) {
                assertTrue(router.move(oldRoot, PointerEventData.position(91, 12, 12)).isPresent(),
                    "root-switch cancellation may interact with another live pointer");
            }
        });
        oldTarget.addEventListener(UiEventType.POINTER_UP, false, event ->
            events.add("up-old:" + ((PointerEventData) event.payload()).pointerId()));
        oldTarget.addEventListener(UiEventType.CLICK, false, event ->
            events.add("click-old:" + ((PointerEventData) event.payload()).pointerId()));
        newTarget.addEventListener(UiEventType.POINTER_DOWN, false, event ->
            events.add("down-new:" + ((PointerEventData) event.payload()).pointerId()));

        router.press(oldRoot, PointerEventData.button(90, 10, 10, PointerButton.PRIMARY));
        router.press(oldRoot, PointerEventData.button(91, 10, 10, PointerButton.PRIMARY));
        assertTrue(router.press(newRoot,
            PointerEventData.button(90, 10, 10, PointerButton.PRIMARY)).isPresent(),
            "pointer 90 must transition to the new root");
        assertTrue(router.release(oldRoot,
            PointerEventData.button(91, 10, 10, PointerButton.PRIMARY)).isPresent(),
            "pointer 91 must retain its independent old-root press");

        assertEquals(1, events.stream().filter(value -> value.equals("cancel-old:90")).count());
        assertEquals(1, events.stream().filter(value -> value.equals("down-new:90")).count());
        assertEquals(1, events.stream().filter(value -> value.equals("up-old:91")).count());
        assertEquals(1, events.stream().filter(value -> value.equals("click-old:91")).count());
        assertTrue(router.cancel(91),
            "pointer 91's independent hover state must remain tracked after its press completes");
        assertFalse(router.cancel(91),
            "cancelling pointer 90 must not leave a second pointer-91 session behind");

        router.close();
        oldRoot.close();
        newRoot.close();
    }


    @Test
    void simultaneousPointersKeepIndependentCapturesAndDragLifecycles() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 220, 60))
            .setHitTestEnabled(false);
        UiElement pressTarget = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement captureA = new UiElement().setBounds(new Bounds2(60, 0, 100, 40));
        UiElement captureB = new UiElement().setBounds(new Bounds2(120, 0, 160, 40));
        root.addChild(pressTarget).addChild(captureA).addChild(captureB);
        UiPointerRouter router = new UiPointerRouter();
        List<String> events = new ArrayList<>();
        for (UiElement capture : List.of(captureA, captureB)) {
            String name = capture == captureA ? "a" : "b";
            for (UiEventType type : List.of(UiEventType.DRAG_START, UiEventType.DRAG_MOVE,
                UiEventType.POINTER_UP, UiEventType.DRAG_END, UiEventType.POINTER_CANCEL)) {
                capture.addEventListener(type, false, event ->
                    events.add(name + ":" + event.type()));
            }
        }
        pressTarget.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("press-cancel:"
                + ((PointerEventData) event.payload()).pointerId()));

        router.press(root, PointerEventData.button(100, 10, 10, PointerButton.PRIMARY));
        router.press(root, PointerEventData.button(200, 10, 10, PointerButton.PRIMARY));
        assertTrue(router.capturePointer(100, captureA));
        assertTrue(router.capturePointer(200, captureB));

        router.move(root, PointerEventData.position(100, 20, 10));
        router.move(root, PointerEventData.position(200, 20, 10));
        assertEquals(List.of("a:DRAG_START", "a:DRAG_MOVE",
            "b:DRAG_START", "b:DRAG_MOVE"), events);

        assertTrue(router.cancel(100));
        assertEquals(1, events.stream().filter(value -> value.equals("a:POINTER_CANCEL")).count());
        assertEquals(0, events.stream().filter(value -> value.equals("b:POINTER_CANCEL")).count(),
            "cancelling pointer A must not release pointer B's capture");

        router.move(root, PointerEventData.position(200, 30, 10));
        router.release(root, PointerEventData.button(200, 30, 10, PointerButton.PRIMARY));
        assertEquals(List.of("a:DRAG_START", "a:DRAG_MOVE",
            "b:DRAG_START", "b:DRAG_MOVE", "press-cancel:100",
            "a:POINTER_CANCEL", "b:DRAG_MOVE", "b:POINTER_UP", "b:DRAG_END"), events,
            "pointer B must complete its own captured drag after pointer A is cancelled");
        assertTrue(router.cancel(200),
            "pointer B retains its independent hover state after completing the press lifecycle");
        assertFalse(router.cancel(200));

        router.close();
        root.close();
    }

    @Test
    void cancellingOnePointerCanReplaceAnotherPointerWithoutStaleCleanup() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 180, 60))
            .setHitTestEnabled(false);
        UiElement targetA = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement targetB = new UiElement().setBounds(new Bounds2(45, 0, 85, 40));
        UiElement captureB = new UiElement().setBounds(new Bounds2(100, 0, 145, 40));
        root.addChild(targetA).addChild(targetB).addChild(captureB);
        UiPointerRouter router = new UiPointerRouter();
        List<String> events = new ArrayList<>();
        boolean[] replaced = {false};

        targetA.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            events.add("a-cancel");
            if (!replaced[0]) {
                replaced[0] = true;
                assertTrue(router.cancel(802),
                    "pointer A's callback must be able to retire pointer B's old session");
                router.press(root,
                    PointerEventData.button(802, 55, 10, PointerButton.PRIMARY));
                assertTrue(router.capturePointer(802, captureB),
                    "the replacement pointer B session must be able to acquire capture");
            }
        });
        targetB.addEventListener(UiEventType.POINTER_CANCEL, false,
            event -> events.add("b-old-cancel"));
        captureB.addEventListener(UiEventType.POINTER_UP, false,
            event -> events.add("b-replacement-up"));
        captureB.addEventListener(UiEventType.DRAG_END, false,
            event -> events.add("b-replacement-drag-end"));

        router.press(root, PointerEventData.button(801, 10, 10, PointerButton.PRIMARY));
        router.press(root, PointerEventData.button(802, 55, 10, PointerButton.PRIMARY));
        assertTrue(router.capturePointer(802, captureB));
        router.move(root, PointerEventData.position(802, 65, 10));

        assertTrue(router.cancel(801));
        assertEquals(List.of("a-cancel", "b-old-cancel"), events,
            "A's cancellation callback runs before it synchronously retires B's old session");

        router.move(root, PointerEventData.position(802, 75, 10));
        router.release(root,
            PointerEventData.button(802, 75, 10, PointerButton.PRIMARY));
        assertEquals(List.of("a-cancel", "b-old-cancel",
            "b-replacement-up", "b-replacement-drag-end"), events,
            "A's stale cancellation must not erase B's replacement press or capture");

        assertTrue(router.cancel(802),
            "the replacement B hover state remains independently tracked");
        assertFalse(router.cancel(802));
        router.close();
        root.close();
    }


    @Test
    void cancelAllAggregatesFailuresInDeterministicPointerOrder() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 80, 80));
        root.addChild(target);
        List<String> events = new ArrayList<>();
        IllegalStateException lowerPointerFailure =
            new IllegalStateException("lower pointer cancellation failed");
        IllegalArgumentException higherPointerFailure =
            new IllegalArgumentException("higher pointer cancellation failed");

        try (UiPointerRouter router = new UiPointerRouter()) {
            target.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
                int pointerId = ((PointerEventData) event.payload()).pointerId();
                events.add("cancel:" + pointerId);
                if (pointerId == 900) throw lowerPointerFailure;
                if (pointerId == 901) throw higherPointerFailure;
            });

            // Insert in reverse order: cancelAll must notify by pointer ID,
            // not by the unspecified iteration order of its backing map.
            router.press(root, PointerEventData.button(
                901, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(
                900, 10, 10, PointerButton.PRIMARY));

            IllegalStateException failure = assertThrows(
                IllegalStateException.class, router::cancelAll);
            assertSame(lowerPointerFailure, failure);
            assertEquals(List.of(higherPointerFailure), List.of(failure.getSuppressed()));
            assertEquals(List.of("cancel:900", "cancel:901"), events);
            assertFalse(router.cancel(900));
            assertFalse(router.cancel(901));
        }

        root.close();
    }



    @Test
    void scrollRoutesNonZeroDeltasAndIgnoresZeroDeltasWithoutChangingHover() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 60, 60));
        root.addChild(target);
        List<String> events = new ArrayList<>();

        try (UiPointerRouter router = new UiPointerRouter()) {
            target.addEventListener(UiEventType.POINTER_ENTER, false,
                event -> events.add("enter"));
            target.addEventListener(UiEventType.SCROLL, false,
                event -> events.add("scroll"));
            target.addEventListener(UiEventType.POINTER_EXIT, false,
                event -> events.add("exit"));

            assertEquals(java.util.Optional.of(target), router.move(root,
                PointerEventData.position(902, 10, 10)));
            assertTrue(router.scroll(root,
                PointerEventData.scroll(902, 10, 10, 0, 0)).isEmpty());
            assertEquals(List.of("enter"), events,
                "a zero-delta scroll must not dispatch or disturb the active hover");

            assertEquals(java.util.Optional.of(target), router.scroll(root,
                PointerEventData.scroll(902, 10, 10, 0, 1)));
            assertEquals(List.of("enter", "scroll"), events);

            assertTrue(router.scroll(root,
                PointerEventData.scroll(902, 90, 90, 0, 0)).isEmpty());
            assertEquals(List.of("enter", "scroll"), events,
                "zero-delta input must not update the pointer's hover position");

            router.move(root, PointerEventData.position(902, 90, 90));
            assertEquals(List.of("enter", "scroll", "exit"), events);
        }

        root.close();
    }

    @Test
    void scrollCallbackCancellingPointerStopsRoutingAndRetiresHover() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 60, 60));
        root.addChild(target);
        List<String> events = new ArrayList<>();

        try (UiPointerRouter router = new UiPointerRouter()) {
            target.addEventListener(UiEventType.POINTER_ENTER, false,
                event -> events.add("enter"));
            target.addEventListener(UiEventType.SCROLL, false, event -> {
                events.add("scroll");
                assertTrue(router.cancel(((PointerEventData) event.payload()).pointerId()));
            });
            target.addEventListener(UiEventType.POINTER_EXIT, false,
                event -> events.add("exit"));

            assertTrue(router.scroll(root, PointerEventData.scroll(903, 10, 10, 0, 1)).isEmpty());
            assertEquals(0, router.trackedPointerCount());
            assertTrue(router.scroll(root, PointerEventData.scroll(903, 10, 10, 0, 1)).isEmpty(),
                "a fresh pointer session is also cancelled by its scroll listener");
            assertEquals(0, router.trackedPointerCount());
        }

        assertEquals(List.of("enter", "scroll", "exit", "enter", "scroll", "exit"), events);
        root.close();
    }


    @Test
    void scrollEnterCallbackInvalidatingTargetDoesNotDispatchScrollAndPrunesPointer() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 60, 60));
        root.addChild(target);
        List<String> events = new ArrayList<>();

        try (UiPointerRouter router = new UiPointerRouter()) {
            target.addEventListener(UiEventType.POINTER_ENTER, false, event -> {
                events.add("enter");
                root.removeChild(target);
            });
            target.addEventListener(UiEventType.POINTER_EXIT, false,
                event -> events.add("exit"));
            target.addEventListener(UiEventType.SCROLL, false,
                event -> events.add("scroll"));

            assertTrue(router.scroll(root,
                PointerEventData.scroll(904, 10, 10, 0, 1)).isEmpty());
            assertEquals(List.of("enter", "exit"), events,
                "an ENTER callback that detaches its target must prevent stale SCROLL delivery");
            assertEquals(0, router.trackedPointerCount(),
                "the invalidated hover must not leave an idle pointer state behind");
        }

        root.close();
    }

    @Test
    void scrollCallbackInvalidatingTargetDefersExitUntilNextPointerSample() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 60, 60));
        root.addChild(target);
        List<String> events = new ArrayList<>();

        try (UiPointerRouter router = new UiPointerRouter()) {
            target.addEventListener(UiEventType.POINTER_ENTER, false,
                event -> events.add("enter"));
            target.addEventListener(UiEventType.SCROLL, false, event -> {
                events.add("scroll");
                root.removeChild(target);
            });
            target.addEventListener(UiEventType.POINTER_EXIT, false,
                event -> events.add("exit"));

            assertTrue(router.scroll(root,
                PointerEventData.scroll(905, 10, 10, 0, 1)).isEmpty());
            assertEquals(List.of("enter", "scroll"), events,
                "SCROLL mutation must not synchronously retire shared hover state");
            assertEquals(1, router.trackedPointerCount(),
                "the hover remains until this pointer supplies its next sample");

            router.move(root, PointerEventData.position(905, 90, 90));
            assertEquals(List.of("enter", "scroll", "exit"), events,
                "the next pointer sample retires the invalidated hover");
            assertEquals(0, router.trackedPointerCount(),
                "the now-idle pointer state is pruned after its EXIT");
        }

        root.close();
    }


    @Test
    void cancellingPointerFromPointerUpReturnsNoStaleTarget() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement target = new UiElement().setBounds(new Bounds2(0, 0, 60, 60));
        root.addChild(target);
        List<UiEventType> events = new ArrayList<>();
        try (UiPointerRouter router = new UiPointerRouter()) {
            target.addEventListener(UiEventType.POINTER_UP, false, event -> {
                events.add(event.type());
                assertTrue(router.cancel(((PointerEventData) event.payload()).pointerId()));
            });
            target.addEventListener(UiEventType.POINTER_CANCEL, false,
                event -> events.add(event.type()));

            router.press(root, PointerEventData.button(940, 10, 10, PointerButton.PRIMARY));
            assertTrue(router.release(root,
                PointerEventData.button(940, 10, 10, PointerButton.PRIMARY)).isEmpty(),
                "release must not return a hit target after its POINTER_UP callback cancels the pointer");
        }
        assertEquals(List.of(UiEventType.POINTER_UP, UiEventType.POINTER_CANCEL), events);
        root.close();
    }
}
