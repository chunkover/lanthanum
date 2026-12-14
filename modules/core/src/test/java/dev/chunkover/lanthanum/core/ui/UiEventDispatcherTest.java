package dev.chunkover.lanthanum.core.ui;

import dev.chunkover.lanthanum.core.ui.event.UiEvent;
import dev.chunkover.lanthanum.core.ui.event.UiEventDispatcher;
import dev.chunkover.lanthanum.core.ui.event.UiEventPhase;
import dev.chunkover.lanthanum.core.ui.event.UiEventType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class UiEventDispatcherTest {
    @Test
    void dispatchesCaptureTargetAndBubbleInOrder() throws Exception {
        UiElement root = new UiElement();
        UiElement panel = new UiElement();
        UiElement button = new UiElement();
        root.addChild(panel);
        panel.addChild(button);
        List<String> order = new ArrayList<>();

        root.addEventListener(UiEventType.CLICK, true, event -> order.add("root-capture"));
        panel.addEventListener(UiEventType.CLICK, true, event -> order.add("panel-capture"));
        button.addEventListener(UiEventType.CLICK, true, event -> order.add("target-capture"));
        button.addEventListener(UiEventType.CLICK, false, event -> order.add("target-bubble"));
        panel.addEventListener(UiEventType.CLICK, false, event -> order.add("panel-bubble"));
        root.addEventListener(UiEventType.CLICK, false, event -> order.add("root-bubble"));

        UiEvent event = new UiEvent(UiEventType.CLICK);
        new UiEventDispatcher().dispatch(button, event);

        assertEquals(List.of(
            "root-capture", "panel-capture", "target-capture",
            "target-bubble", "panel-bubble", "root-bubble"
        ), order);
        assertSame(button, event.target());
        assertNull(event.currentTarget());
        assertEquals(UiEventPhase.NONE, event.phase());
        assertFalse(event.isDispatching());
        root.close();
    }

    @Test
    void stopPropagationPreventsLaterAncestors() throws Exception {
        UiElement root = new UiElement();
        UiElement child = new UiElement();
        root.addChild(child);
        List<String> order = new ArrayList<>();
        child.addEventListener(UiEventType.CLICK, false, event -> {
            order.add("child");
            event.stopPropagation();
        });
        root.addEventListener(UiEventType.CLICK, false, event -> order.add("root"));

        new UiEventDispatcher().dispatch(child, new UiEvent(UiEventType.CLICK));
        assertEquals(List.of("child"), order);
        root.close();
    }

    @Test
    void immediateStopPreventsOtherListenersOnSameTarget() throws Exception {
        UiElement element = new UiElement();
        List<String> order = new ArrayList<>();
        element.addEventListener(UiEventType.CLICK, false,
            event -> event.stopImmediatePropagation());
        element.addEventListener(UiEventType.CLICK, false,
            event -> order.add("should-not-run"));

        new UiEventDispatcher().dispatch(element, new UiEvent(UiEventType.CLICK));
        assertTrue(order.isEmpty());
        element.close();
    }

    @Test
    void immediateStopDuringTargetCaptureAlsoStopsTargetBubble() throws Exception {
        UiElement element = new UiElement();
        List<String> order = new ArrayList<>();
        element.addEventListener(UiEventType.CLICK, true, event -> {
            order.add("capture");
            event.stopImmediatePropagation();
        });
        element.addEventListener(UiEventType.CLICK, false, event -> order.add("bubble"));

        new UiEventDispatcher().dispatch(element, new UiEvent(UiEventType.CLICK));
        assertEquals(List.of("capture"), order);
        element.close();
    }

    @Test
    void listenerSubscriptionCanBeClosed() throws Exception {
        UiElement element = new UiElement();
        List<String> order = new ArrayList<>();
        AutoCloseable subscription = element.addEventListener(
            UiEventType.CLICK, false, event -> order.add("clicked")
        );
        subscription.close();

        new UiEventDispatcher().dispatch(element, new UiEvent(UiEventType.CLICK));
        assertTrue(order.isEmpty());
        element.close();
    }

    @Test
    void preventsCyclesAndDisposesDescendants() {
        UiElement root = new UiElement();
        UiElement child = new UiElement();
        root.addChild(child);
        assertThrows(IllegalArgumentException.class, () -> child.addChild(root));
        root.close();
        assertTrue(child.isDisposed());
        assertThrows(IllegalStateException.class, child::children);
    }
}
