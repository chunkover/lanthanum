package dev.chunkover.lanthanum.core.ui;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.ui.event.PointerButton;
import dev.chunkover.lanthanum.core.ui.event.PointerEventData;
import dev.chunkover.lanthanum.core.ui.event.UiEventType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class UiPointerRouterCrossPointerCancelAllTest {
    @Test
    void cancelAllSnapshotDoesNotEraseAnotherPointersReentrantReplacement() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 60))
            .setHitTestEnabled(false);
        UiElement targetA = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement targetB = new UiElement().setBounds(new Bounds2(45, 0, 85, 40));
        root.addChild(targetA).addChild(targetB);

        try (UiPointerRouter router = new UiPointerRouter()) {
            List<String> events = new ArrayList<>();
            targetA.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
                events.add("a-cancel");
                router.cancelAll();
            });
            targetB.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
                events.add("b-old-cancel");
                router.press(root,
                    PointerEventData.button(922, 55, 10, PointerButton.PRIMARY));
            });
            targetB.addEventListener(UiEventType.POINTER_UP, false,
                event -> events.add("b-new-up"));

            router.press(root, PointerEventData.button(921, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(922, 55, 10, PointerButton.PRIMARY));

            assertTrue(router.cancel(921));
            assertEquals(List.of("a-cancel", "b-old-cancel"), events);

            router.release(root,
                PointerEventData.button(922, 55, 10, PointerButton.PRIMARY));
            assertEquals(List.of("a-cancel", "b-old-cancel", "b-new-up"), events,
                "cancelAll must finish its detached snapshot without removing B's new session");

            root.close();
        }
    }
}
