package dev.chunkover.lanthanum.core.ui;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.ui.event.PointerButton;
import dev.chunkover.lanthanum.core.ui.event.PointerEventData;
import dev.chunkover.lanthanum.core.ui.event.UiEventType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class UiPointerRouterCrossPointerRootSwitchTest {
    @Test
    void cancellationCallbackCanSwitchAnotherPointersRootWithoutStaleCleanup() {
        UiElement rootA = new UiElement().setBounds(new Bounds2(0, 0, 60, 60))
            .setHitTestEnabled(false);
        UiElement targetA = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        rootA.addChild(targetA);

        UiElement oldRootB = new UiElement().setBounds(new Bounds2(0, 0, 60, 60))
            .setHitTestEnabled(false);
        UiElement oldTargetB = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        oldRootB.addChild(oldTargetB);

        UiElement newRootB = new UiElement().setBounds(new Bounds2(0, 0, 60, 60))
            .setHitTestEnabled(false);
        UiElement newTargetB = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        newRootB.addChild(newTargetB);

        try (UiPointerRouter router = new UiPointerRouter()) {
            List<String> events = new ArrayList<>();
            targetA.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
                events.add("a-cancel");
                router.press(newRootB,
                    PointerEventData.button(922, 10, 10, PointerButton.PRIMARY));
            });
            oldTargetB.addEventListener(UiEventType.POINTER_CANCEL, false,
                event -> events.add("b-old-cancel"));
            newTargetB.addEventListener(UiEventType.POINTER_UP, false,
                event -> events.add("b-new-up"));

            router.press(rootA, PointerEventData.button(921, 10, 10, PointerButton.PRIMARY));
            router.press(oldRootB,
                PointerEventData.button(922, 10, 10, PointerButton.PRIMARY));

            assertTrue(router.cancel(921));
            assertEquals(List.of("a-cancel", "b-old-cancel"), events);

            router.release(newRootB,
                PointerEventData.button(922, 10, 10, PointerButton.PRIMARY));
            assertEquals(List.of("a-cancel", "b-old-cancel", "b-new-up"), events,
                "A's outer cancellation must not erase B's session established on its new root");

            rootA.close();
            oldRootB.close();
            newRootB.close();
        }
    }
}
