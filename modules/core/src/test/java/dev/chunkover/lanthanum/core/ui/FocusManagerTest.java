package dev.chunkover.lanthanum.core.ui;

import dev.chunkover.lanthanum.core.ui.event.UiEventType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FocusManagerTest {
    @Test
    void traversesFocusableElementsInDepthFirstOrder() {
        UiElement root = new UiElement();
        UiElement group = new UiElement();
        UiElement first = new UiElement().setFocusable(true);
        UiElement second = new UiElement().setFocusable(true);
        UiElement third = new UiElement().setFocusable(true);
        root.addChild(group).addChild(third);
        group.addChild(first).addChild(second);

        try (FocusManager focus = new FocusManager(root)) {
            assertTrue(focus.moveFocus(true));
            assertSame(first, focus.focused().orElseThrow());
            assertTrue(focus.moveFocus(true));
            assertSame(second, focus.focused().orElseThrow());
            assertTrue(focus.moveFocus(true));
            assertSame(third, focus.focused().orElseThrow());
            assertTrue(focus.moveFocus(true));
            assertSame(first, focus.focused().orElseThrow());
            assertTrue(focus.moveFocus(false));
            assertSame(third, focus.focused().orElseThrow());
        }
        root.close();
    }

    @Test
    void sendsFocusLostAndGainedEventsInOrder() {
        UiElement root = new UiElement();
        UiElement first = new UiElement().setFocusable(true);
        UiElement second = new UiElement().setFocusable(true);
        root.addChild(first).addChild(second);
        List<String> events = new ArrayList<>();
        first.addEventListener(UiEventType.FOCUS_GAINED, false, event -> events.add("first+"));
        first.addEventListener(UiEventType.FOCUS_LOST, false, event -> events.add("first-"));
        second.addEventListener(UiEventType.FOCUS_GAINED, false, event -> events.add("second+"));

        try (FocusManager focus = new FocusManager(root)) {
            assertTrue(focus.requestFocus(first));
            assertTrue(focus.requestFocus(second));
            assertEquals(List.of("first+", "first-", "second+"), events);
        }
        root.close();
    }

    @Test
    void rejectsDetachedDisabledAndNonFocusableElements() {
        UiElement root = new UiElement();
        UiElement detached = new UiElement().setFocusable(true);
        UiElement disabled = new UiElement().setFocusable(true).setEnabled(false);
        UiElement plain = new UiElement();
        root.addChild(disabled).addChild(plain);

        try (FocusManager focus = new FocusManager(root)) {
            assertFalse(focus.requestFocus(detached));
            assertFalse(focus.requestFocus(disabled));
            assertFalse(focus.requestFocus(plain));
            assertTrue(focus.focused().isEmpty());
        }
        root.close();
        detached.close();
    }

    @Test
    void hiddenAncestorRemovesDescendantFromTraversal() {
        UiElement root = new UiElement();
        UiElement hidden = new UiElement().setVisible(false);
        UiElement hiddenChild = new UiElement().setFocusable(true);
        UiElement visible = new UiElement().setFocusable(true);
        root.addChild(hidden).addChild(visible);
        hidden.addChild(hiddenChild);

        try (FocusManager focus = new FocusManager(root)) {
            assertTrue(focus.moveFocus(true));
            assertSame(visible, focus.focused().orElseThrow());
        }
        root.close();
    }

    @Test
    void dispatchesKeyboardEventsToFocusedTarget() {
        UiElement root = new UiElement();
        UiElement input = new UiElement().setFocusable(true);
        root.addChild(input);
        List<UiEventType> received = new ArrayList<>();
        input.addEventListener(UiEventType.KEY_DOWN, false,
            event -> received.add(event.type()));

        try (FocusManager focus = new FocusManager(root)) {
            assertTrue(focus.requestFocus(input));
            assertTrue(focus.dispatchToFocused(
                new dev.chunkover.lanthanum.core.ui.event.UiEvent(UiEventType.KEY_DOWN)
            ));
            assertEquals(List.of(UiEventType.KEY_DOWN), received);
        }
        root.close();
    }

    @Test
    void reentrantFocusLossHandlerSupersedesThePendingGain() {
        UiElement root = new UiElement();
        UiElement first = new UiElement().setFocusable(true);
        UiElement second = new UiElement().setFocusable(true);
        UiElement third = new UiElement().setFocusable(true);
        root.addChild(first).addChild(second).addChild(third);
        List<String> events = new ArrayList<>();
        FocusManager[] holder = new FocusManager[1];
        first.addEventListener(UiEventType.FOCUS_GAINED, false, event -> events.add("first+"));
        first.addEventListener(UiEventType.FOCUS_LOST, false, event -> {
            events.add("first-");
            assertTrue(holder[0].requestFocus(third));
        });
        second.addEventListener(UiEventType.FOCUS_GAINED, false, event -> events.add("second+"));
        third.addEventListener(UiEventType.FOCUS_GAINED, false, event -> events.add("third+"));

        try (FocusManager focus = new FocusManager(root)) {
            holder[0] = focus;
            assertTrue(focus.requestFocus(first));
            assertTrue(focus.requestFocus(second));
            assertSame(third, focus.focused().orElseThrow());
            assertEquals(List.of("first+", "first-", "third+"), events);
        }
        root.close();
    }


    @Test
    void focusGainedHandlerHidingTargetImmediatelyReleasesFocus() {
        UiElement root = new UiElement();
        UiElement input = new UiElement().setFocusable(true);
        root.addChild(input);
        List<UiEventType> events = new ArrayList<>();
        input.addEventListener(UiEventType.FOCUS_GAINED, false, event -> {
            events.add(event.type());
            input.setVisible(false);
        });
        input.addEventListener(UiEventType.FOCUS_LOST, false,
            event -> events.add(event.type()));

        try (FocusManager focus = new FocusManager(root)) {
            assertFalse(focus.requestFocus(input));
            assertTrue(focus.focused().isEmpty());
            assertEquals(List.of(UiEventType.FOCUS_GAINED, UiEventType.FOCUS_LOST), events);
        }
        root.close();
    }

    @Test
    void focusGainedHandlerDetachingTargetImmediatelyReleasesFocus() {
        UiElement root = new UiElement();
        UiElement input = new UiElement().setFocusable(true);
        root.addChild(input);
        List<UiEventType> events = new ArrayList<>();
        input.addEventListener(UiEventType.FOCUS_GAINED, false, event -> {
            events.add(event.type());
            root.removeChild(input);
        });
        input.addEventListener(UiEventType.FOCUS_LOST, false,
            event -> events.add(event.type()));

        try (FocusManager focus = new FocusManager(root)) {
            assertFalse(focus.requestFocus(input));
            assertTrue(focus.focused().isEmpty());
            assertEquals(List.of(UiEventType.FOCUS_GAINED, UiEventType.FOCUS_LOST), events);
        }
        root.close();
        input.close();
    }


}