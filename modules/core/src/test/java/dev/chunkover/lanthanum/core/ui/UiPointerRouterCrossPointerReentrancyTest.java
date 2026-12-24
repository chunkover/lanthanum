package dev.chunkover.lanthanum.core.ui;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.ui.event.PointerButton;
import dev.chunkover.lanthanum.core.ui.event.PointerEventData;
import dev.chunkover.lanthanum.core.ui.event.UiEventType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class UiPointerRouterCrossPointerReentrancyTest {
    @Test
    void dragCallbackCanReplaceAnotherPointersCapture() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 220, 60))
            .setHitTestEnabled(false);
        UiElement pressTarget = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement captureA = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        UiElement captureB = new UiElement().setBounds(new Bounds2(100, 0, 140, 40));
        UiElement replacementB = new UiElement().setBounds(new Bounds2(160, 0, 200, 40));
        root.addChild(pressTarget).addChild(captureA).addChild(captureB).addChild(replacementB);

        try (UiPointerRouter router = new UiPointerRouter()) {
            List<String> events = new ArrayList<>();
            captureA.addEventListener(UiEventType.DRAG_MOVE, false, event -> {
                events.add("a-drag");
                assertTrue(router.capturePointer(902, replacementB));
            });
            captureB.addEventListener(UiEventType.DRAG_MOVE, false,
                event -> events.add("b-old-drag"));
            replacementB.addEventListener(UiEventType.DRAG_MOVE, false,
                event -> events.add("b-new-drag"));
            replacementB.addEventListener(UiEventType.POINTER_UP, false,
                event -> events.add("b-new-up"));

            router.press(root, PointerEventData.button(901, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(902, 10, 10, PointerButton.PRIMARY));
            assertTrue(router.capturePointer(901, captureA));
            assertTrue(router.capturePointer(902, captureB));

            router.move(root, PointerEventData.position(901, 20, 10));
            assertEquals(List.of("a-drag"), events);
            router.move(root, PointerEventData.position(902, 20, 10));
            router.release(root, PointerEventData.button(902, 20, 10, PointerButton.PRIMARY));
            assertEquals(List.of("a-drag", "b-new-drag", "b-new-up"), events);

            root.close();
        }
    }

    @Test
    void throwingDragCallbackDoesNotDamageAnotherPointersSession() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 180, 60))
            .setHitTestEnabled(false);
        UiElement pressTarget = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement captureA = new UiElement().setBounds(new Bounds2(50, 0, 90, 40));
        UiElement captureB = new UiElement().setBounds(new Bounds2(100, 0, 145, 40));
        root.addChild(pressTarget).addChild(captureA).addChild(captureB);

        try (UiPointerRouter router = new UiPointerRouter()) {
            List<UiEventType> eventsB = new ArrayList<>();
            captureA.addEventListener(UiEventType.DRAG_MOVE, false,
                event -> { throw new IllegalStateException("pointer A failure"); });
            for (UiEventType type : List.of(UiEventType.DRAG_MOVE,
                UiEventType.POINTER_UP, UiEventType.DRAG_END)) {
                captureB.addEventListener(type, false, event -> eventsB.add(event.type()));
            }

            router.press(root, PointerEventData.button(911, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(912, 10, 10, PointerButton.PRIMARY));
            assertTrue(router.capturePointer(911, captureA));
            assertTrue(router.capturePointer(912, captureB));

            assertThrows(IllegalStateException.class,
                () -> router.move(root, PointerEventData.position(911, 20, 10)));
            router.move(root, PointerEventData.position(912, 20, 10));
            router.release(root,
                PointerEventData.button(912, 20, 10, PointerButton.PRIMARY));
            assertEquals(List.of(UiEventType.DRAG_MOVE, UiEventType.POINTER_UP,
                UiEventType.DRAG_END), eventsB);

            root.close();
        }
    }
}
