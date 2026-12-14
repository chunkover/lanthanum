package dev.chunkover.lanthanum.core.ui;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.ui.event.PointerButton;
import dev.chunkover.lanthanum.core.ui.event.PointerEventData;
import dev.chunkover.lanthanum.core.ui.event.UiEventType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class UiPointerRouterTest {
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
            router.release(root, PointerEventData.button(0, 20, 20, PointerButton.PRIMARY));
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

        assertEquals(List.of(UiEventType.POINTER_CANCEL, UiEventType.POINTER_EXIT), events);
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
}
