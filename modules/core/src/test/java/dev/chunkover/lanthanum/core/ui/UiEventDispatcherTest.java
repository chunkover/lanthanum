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
    void keepsOriginalPropagationPathWhenTargetIsDetachedDuringCapture() throws Exception {
        UiElement root = new UiElement();
        UiElement target = new UiElement();
        root.addChild(target);
        List<String> order = new ArrayList<>();
        root.addEventListener(UiEventType.CLICK, true, event -> {
            order.add("capture");
            root.removeChild(target);
        });
        target.addEventListener(UiEventType.CLICK, false, event -> order.add("target"));
        root.addEventListener(UiEventType.CLICK, false, event -> order.add("bubble"));

        new UiEventDispatcher().dispatch(target, new UiEvent(UiEventType.CLICK));

        assertNull(target.parent());
        assertEquals(List.of("capture", "target", "bubble"), order);
        root.close();
        target.close();
    }

    @Test
    void reparentingDuringTargetDoesNotRedirectCurrentBubblePath() throws Exception {
        UiElement oldRoot = new UiElement();
        UiElement oldParent = new UiElement();
        UiElement newRoot = new UiElement();
        UiElement newParent = new UiElement();
        UiElement target = new UiElement();
        oldRoot.addChild(oldParent);
        oldParent.addChild(target);
        newRoot.addChild(newParent);
        List<String> order = new ArrayList<>();
        target.addEventListener(UiEventType.CLICK, false, event -> {
            order.add("target");
            newParent.addChild(target);
        });
        oldParent.addEventListener(UiEventType.CLICK, false, event -> order.add("old-parent"));
        oldRoot.addEventListener(UiEventType.CLICK, false, event -> order.add("old-root"));
        newParent.addEventListener(UiEventType.CLICK, false, event -> order.add("new-parent"));
        newRoot.addEventListener(UiEventType.CLICK, false, event -> order.add("new-root"));

        new UiEventDispatcher().dispatch(target, new UiEvent(UiEventType.CLICK));

        assertSame(newParent, target.parent());
        assertEquals(List.of("target", "old-parent", "old-root"), order);
        oldRoot.close();
        newRoot.close();
    }

    @Test
    void disposingTargetDuringCaptureStopsDispatchWithoutInvokingDisposedTarget() throws Exception {
        UiElement root = new UiElement();
        UiElement target = new UiElement();
        root.addChild(target);
        List<String> order = new ArrayList<>();
        root.addEventListener(UiEventType.CLICK, true, event -> {
            order.add("capture");
            target.close();
        });
        target.addEventListener(UiEventType.CLICK, false, event -> order.add("target"));
        root.addEventListener(UiEventType.CLICK, false, event -> order.add("bubble"));

        assertDoesNotThrow(() ->
            new UiEventDispatcher().dispatch(target, new UiEvent(UiEventType.CLICK))
        );

        assertTrue(target.isDisposed());
        assertEquals(List.of("capture"), order);
        root.close();
    }

    @Test
    void stopsRemainingListenersWhenCurrentElementIsDisposed() throws Exception {
        UiElement target = new UiElement();
        List<String> order = new ArrayList<>();
        target.addEventListener(UiEventType.CLICK, true, event -> {
            order.add("dispose");
            target.close();
        });
        target.addEventListener(UiEventType.CLICK, true, event -> order.add("must-not-run"));

        assertDoesNotThrow(() ->
            new UiEventDispatcher().dispatch(target, new UiEvent(UiEventType.CLICK))
        );

        assertEquals(List.of("dispose"), order);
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
