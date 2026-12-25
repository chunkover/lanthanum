package dev.chunkover.lanthanum.core.ui;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.ui.event.PointerButton;
import dev.chunkover.lanthanum.core.ui.event.PointerEventData;
import dev.chunkover.lanthanum.core.ui.event.UiEventType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class UiPointerRouterSharedTargetTest {
    @Test
    void simultaneousPointersCanCompleteIndependentPressesOnTheSameElement() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 60))
            .setHitTestEnabled(false);
        UiElement shared = new UiElement().setBounds(new Bounds2(0, 0, 80, 40));
        root.addChild(shared);

        try (UiPointerRouter router = new UiPointerRouter()) {
            List<String> events = new ArrayList<>();
            for (UiEventType type : List.of(
                UiEventType.POINTER_DOWN, UiEventType.POINTER_UP, UiEventType.CLICK
            )) {
                shared.addEventListener(type, false, event -> {
                    PointerEventData data = (PointerEventData) event.payload();
                    events.add(type + ":" + data.pointerId());
                });
            }

            router.press(root, PointerEventData.button(
                931, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(
                932, 10, 10, PointerButton.PRIMARY));

            router.release(root, PointerEventData.button(
                931, 10, 10, PointerButton.PRIMARY));
            router.release(root, PointerEventData.button(
                932, 10, 10, PointerButton.PRIMARY));

            assertEquals(List.of(
                "POINTER_DOWN:931", "POINTER_DOWN:932",
                "POINTER_UP:931", "CLICK:931",
                "POINTER_UP:932", "CLICK:932"
            ), events);

            root.close();
        }
    }

    @Test
    void throwingCancellationForOnePointerDoesNotDamageAnotherPressOnTheSameElement() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 60))
            .setHitTestEnabled(false);
        UiElement shared = new UiElement().setBounds(new Bounds2(0, 0, 80, 40));
        root.addChild(shared);

        try (UiPointerRouter router = new UiPointerRouter()) {
            List<String> events = new ArrayList<>();
            shared.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
                PointerEventData data = (PointerEventData) event.payload();
                if (data.pointerId() == 941) {
                    events.add("CANCEL:941");
                    throw new IllegalStateException("pointer 941 cancellation failure");
                }
            });
            shared.addEventListener(UiEventType.POINTER_UP, false, event -> {
                PointerEventData data = (PointerEventData) event.payload();
                events.add("UP:" + data.pointerId());
            });
            shared.addEventListener(UiEventType.CLICK, false, event -> {
                PointerEventData data = (PointerEventData) event.payload();
                events.add("CLICK:" + data.pointerId());
            });

            router.press(root, PointerEventData.button(
                941, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(
                942, 10, 10, PointerButton.PRIMARY));

            assertThrows(IllegalStateException.class, () -> router.cancel(941));
            router.release(root, PointerEventData.button(
                942, 10, 10, PointerButton.PRIMARY));

            assertEquals(List.of("CANCEL:941", "UP:942", "CLICK:942"), events);

            root.close();
        }
    }
}
