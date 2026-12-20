package dev.chunkover.lanthanum.core.ui;

import dev.chunkover.lanthanum.core.math.Transform3;
import dev.chunkover.lanthanum.core.placement.PlacementContext;
import dev.chunkover.lanthanum.core.runtime.SpatialRuntime;
import dev.chunkover.lanthanum.core.placement.WorldPlacement;
import dev.chunkover.lanthanum.core.scene.SpatialNode;
import dev.chunkover.lanthanum.core.ui.event.TextInputEventData;
import dev.chunkover.lanthanum.core.ui.event.UiEventType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SpatialRuntimeFocusManagerTest {
    @Test
    void traversesFocusAcrossSpatialUiRootsAndRoutesTextSeparately() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement firstRoot = new UiElement().setHitTestEnabled(false);
        UiElement first = new UiElement().setFocusable(true);
        UiElement secondRoot = new UiElement().setHitTestEnabled(false);
        UiElement second = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        firstRoot.addChild(first);
        secondRoot.addChild(second);

        SpatialNode firstSurface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        SpatialNode secondSurface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        firstSurface.setUiRoot(firstRoot);
        secondSurface.setUiRoot(secondRoot);
        instance.scene().root().addChild(firstSurface).addChild(secondSurface);

        List<UiEventType> received = new ArrayList<>();
        second.addEventListener(UiEventType.TEXT_INPUT, false, event -> received.add(event.type()));

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            focus.synchronize();
            assertTrue(focus.moveFocus(true));
            assertSame(first, focus.focused().orElseThrow());
            assertTrue(focus.moveFocus(true));
            assertSame(second, focus.focused().orElseThrow());
            assertTrue(focus.dispatchTextInput(TextInputEventData.committed("日本語")));
            assertEquals(List.of(UiEventType.TEXT_INPUT), received);
        }

        runtime.close();
        firstRoot.close();
        secondRoot.close();
    }

    @Test
    void textInputIsEnabledOnlyForTheFocusedElementThatOptsIn() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement button = new UiElement().setFocusable(true);
        UiElement textField = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        root.addChild(button).addChild(textField);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            assertTrue(focus.requestFocus(button));
            assertFalse(focus.focusedAcceptsTextInput());
            assertTrue(focus.requestFocus(textField));
            assertTrue(focus.focusedAcceptsTextInput());
            textField.setAcceptsTextInput(false);
            assertFalse(focus.focusedAcceptsTextInput());
            textField.setAcceptsTextInput(true);
            assertTrue(focus.focusedAcceptsTextInput());
            assertTrue(focus.clearFocus());
            assertFalse(focus.focusedAcceptsTextInput());
        }
        runtime.close();
        root.close();
    }

    @Test
    void releasesFocusWhenItsSpatialUiRootIsRemoved() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement input = new UiElement().setFocusable(true);
        root.addChild(input);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            assertTrue(focus.requestFocus(input));
            instance.scene().root().removeChild(surface);
            focus.synchronize();
            assertTrue(focus.focused().isEmpty());
        }

        runtime.close();
        root.close();
    }
    @Test
    void tabAndShiftTabInitiateAndReverseFocusTraversal() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement first = new UiElement().setFocusable(true);
        UiElement second = new UiElement().setFocusable(true);
        root.addChild(first);
        root.addChild(second);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            var tab = new dev.chunkover.lanthanum.core.ui.event.KeyEventData(
                dev.chunkover.lanthanum.core.ui.event.KeyCode.TAB, java.util.Set.of(),
                dev.chunkover.lanthanum.core.ui.event.KeyEventData.KeyLocation.STANDARD, false);
            var shiftTab = new dev.chunkover.lanthanum.core.ui.event.KeyEventData(
                dev.chunkover.lanthanum.core.ui.event.KeyCode.TAB,
                java.util.Set.of(dev.chunkover.lanthanum.core.ui.event.KeyModifier.SHIFT),
                dev.chunkover.lanthanum.core.ui.event.KeyEventData.KeyLocation.STANDARD, false);

            assertTrue(focus.dispatchKeyDown(tab));
            assertSame(first, focus.focused().orElseThrow());
            assertTrue(focus.dispatchKeyDown(shiftTab));
            assertSame(second, focus.focused().orElseThrow());
        }

        runtime.close();
        root.close();
    }

    @Test
    void tabKeyRepeatDoesNotAdvanceFocusAndReleaseIsConsumed() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement first = new UiElement().setFocusable(true);
        UiElement second = new UiElement().setFocusable(true);
        root.addChild(first).addChild(second);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            var tab = new dev.chunkover.lanthanum.core.ui.event.KeyEventData(
                dev.chunkover.lanthanum.core.ui.event.KeyCode.TAB, java.util.Set.of(),
                dev.chunkover.lanthanum.core.ui.event.KeyEventData.KeyLocation.STANDARD, false);
            var repeatTab = new dev.chunkover.lanthanum.core.ui.event.KeyEventData(
                dev.chunkover.lanthanum.core.ui.event.KeyCode.TAB, java.util.Set.of(),
                dev.chunkover.lanthanum.core.ui.event.KeyEventData.KeyLocation.STANDARD, true);

            assertTrue(focus.dispatchKeyDown(tab));
            assertSame(first, focus.focused().orElseThrow());
            assertTrue(focus.dispatchKeyDown(repeatTab));
            assertSame(first, focus.focused().orElseThrow());
            assertTrue(focus.dispatchKeyUp(tab));
            assertTrue(focus.dispatchKeyDown(tab));
            assertSame(second, focus.focused().orElseThrow());
        }

        runtime.close();
        root.close();
    }

    @Test
    void cancelsPressedKeyOnFocusTransferAndDoesNotSendReleaseToNewOwner() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement first = new UiElement().setFocusable(true);
        UiElement second = new UiElement().setFocusable(true);
        root.addChild(first).addChild(second);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        List<UiEventType> firstEvents = new ArrayList<>();
        List<UiEventType> secondEvents = new ArrayList<>();
        first.addEventListener(UiEventType.KEY_DOWN, false, event -> firstEvents.add(event.type()));
        first.addEventListener(UiEventType.KEY_CANCEL, false, event -> firstEvents.add(event.type()));
        first.addEventListener(UiEventType.KEY_UP, false, event -> firstEvents.add(event.type()));
        second.addEventListener(UiEventType.KEY_UP, false, event -> secondEvents.add(event.type()));

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            assertTrue(focus.requestFocus(first));
            var key = new dev.chunkover.lanthanum.core.ui.event.KeyEventData(
                dev.chunkover.lanthanum.core.ui.event.KeyCode.named("KEY_A"), java.util.Set.of(),
                dev.chunkover.lanthanum.core.ui.event.KeyEventData.KeyLocation.STANDARD, false);
            assertTrue(focus.dispatchKeyDown(key));
            assertTrue(focus.requestFocus(second));
            assertFalse(focus.dispatchKeyUp(key));
            assertEquals(List.of(UiEventType.KEY_DOWN, UiEventType.KEY_CANCEL), firstEvents);
            assertTrue(secondEvents.isEmpty());
        }

        runtime.close();
        root.close();
    }

    @Test
    void ignoresControlTabForTraversalAndDispatchesItAsAKeyEvent() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement input = new UiElement().setFocusable(true);
        root.addChild(input);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        List<Object> keyEvents = new ArrayList<>();
        input.addEventListener(UiEventType.KEY_DOWN, false, event -> keyEvents.add(event.payload()));

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            assertTrue(focus.requestFocus(input));
            var controlTab = new dev.chunkover.lanthanum.core.ui.event.KeyEventData(
                dev.chunkover.lanthanum.core.ui.event.KeyCode.TAB,
                java.util.Set.of(dev.chunkover.lanthanum.core.ui.event.KeyModifier.CONTROL),
                dev.chunkover.lanthanum.core.ui.event.KeyEventData.KeyLocation.STANDARD, false);
            assertTrue(focus.dispatchKeyDown(controlTab));
            assertSame(input, focus.focused().orElseThrow());
            assertEquals(List.of(controlTab), keyEvents);
        }

        runtime.close();
        root.close();
    }

    @Test
    void synchronizesSafelyAfterRuntimeIsClosedFirst() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement input = new UiElement().setFocusable(true);
        root.addChild(input);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime);
        assertTrue(focus.requestFocus(input));
        runtime.close();
        assertTrue(focus.focused().isEmpty());
        focus.close();
        root.close();
    }


    @Test
    void cancelsImeCompositionBeforeTheFocusedElementChanges() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement first = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        UiElement second = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        root.addChild(first).addChild(second);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        List<TextInputEventData> firstEvents = new ArrayList<>();
        first.addEventListener(UiEventType.TEXT_INPUT, false,
            event -> firstEvents.add((TextInputEventData) event.payload()));

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            assertTrue(focus.requestFocus(first));
            assertTrue(focus.dispatchTextInput(TextInputEventData.composition("かな", 2, 2)));
            assertTrue(focus.requestFocus(second));
            assertEquals(2, firstEvents.size());
            assertEquals(TextInputEventData.Type.COMPOSITION_UPDATE, firstEvents.get(0).type());
            assertEquals(TextInputEventData.cancelComposition(), firstEvents.get(1));
            assertTrue(focus.dispatchTextInput(TextInputEventData.committed("入力")));
        }

        runtime.close();
        root.close();
    }

    @Test
    void cancelsImeCompositionWhenItsOwnerStopsAcceptingTextInput() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement input = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        root.addChild(input);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        List<TextInputEventData> events = new ArrayList<>();
        input.addEventListener(UiEventType.TEXT_INPUT, false,
            event -> events.add((TextInputEventData) event.payload()));

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            assertTrue(focus.requestFocus(input));
            assertTrue(focus.dispatchTextInput(TextInputEventData.composition("test", 4, 4)));
            input.setAcceptsTextInput(false);
            assertFalse(focus.focusedAcceptsTextInput());
            assertEquals(TextInputEventData.Type.CANCEL, events.get(1).type());
        }

        runtime.close();
        root.close();
    }


    @Test
    void cancelsCompositionWhenItsUpdateHandlerTransfersFocusReentrantly() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement first = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        UiElement second = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        root.addChild(first).addChild(second);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        List<TextInputEventData.Type> types = new ArrayList<>();
        SpatialRuntimeFocusManager[] focusHolder = new SpatialRuntimeFocusManager[1];
        first.addEventListener(UiEventType.TEXT_INPUT, false, event -> {
            TextInputEventData data = (TextInputEventData) event.payload();
            types.add(data.type());
            if (data.type() == TextInputEventData.Type.COMPOSITION_UPDATE) {
                // The focus transfer happens synchronously inside event dispatch.
                assertTrue(focusHolder[0].requestFocus(second));
            }
        });

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            focusHolder[0] = focus;
            assertTrue(focus.requestFocus(first));
            assertTrue(focus.dispatchTextInput(TextInputEventData.composition("かな", 2, 2)));
            assertSame(second, focus.focused().orElseThrow());
            assertEquals(List.of(
                TextInputEventData.Type.COMPOSITION_UPDATE,
                TextInputEventData.Type.CANCEL
            ), types);
        }

        runtime.close();
        root.close();
    }


    @Test
    void reentrantCompositionCancellationSupersedesPendingFocusRequest() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement first = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        UiElement second = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        UiElement third = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        root.addChild(first).addChild(second).addChild(third);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        SpatialRuntimeFocusManager[] holder = new SpatialRuntimeFocusManager[1];
        first.addEventListener(UiEventType.TEXT_INPUT, false, event -> {
            TextInputEventData data = (TextInputEventData) event.payload();
            if (data.type() == TextInputEventData.Type.CANCEL) {
                assertTrue(holder[0].requestFocus(second));
            }
        });

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            holder[0] = focus;
            assertTrue(focus.requestFocus(first));
            assertTrue(focus.dispatchTextInput(TextInputEventData.composition("かな", 2, 2)));
            assertFalse(focus.requestFocus(third));
            assertSame(second, focus.focused().orElseThrow());
        }

        runtime.close();
        root.close();
    }


    @Test
    void rootRemovalPublishesNewRegistryBeforeCompositionCancellationCallbacks() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement removedRoot = new UiElement().setHitTestEnabled(false);
        UiElement composingInput = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        removedRoot.addChild(composingInput);
        UiElement survivingRoot = new UiElement().setHitTestEnabled(false);
        UiElement survivingInput = new UiElement().setFocusable(true);
        survivingRoot.addChild(survivingInput);

        SpatialNode removedSurface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        SpatialNode survivingSurface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        removedSurface.setUiRoot(removedRoot);
        survivingSurface.setUiRoot(survivingRoot);
        instance.scene().root().addChild(removedSurface).addChild(survivingSurface);

        SpatialRuntimeFocusManager[] holder = new SpatialRuntimeFocusManager[1];
        composingInput.addEventListener(UiEventType.TEXT_INPUT, false, event -> {
            TextInputEventData data = (TextInputEventData) event.payload();
            if (data.type() == TextInputEventData.Type.CANCEL) {
                assertTrue(holder[0].requestFocus(survivingInput));
            }
        });

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            holder[0] = focus;
            assertTrue(focus.requestFocus(composingInput));
            assertTrue(focus.dispatchTextInput(TextInputEventData.composition("かな", 2, 2)));
            instance.scene().root().removeChild(removedSurface);
            focus.synchronize();
            assertSame(survivingInput, focus.focused().orElseThrow());
            assertFalse(focus.requestFocus(composingInput));
        }

        runtime.close();
        removedRoot.close();
        survivingRoot.close();
    }

    @Test
    void closePublishesClosedStateBeforeCompositionCancellationCallbacks() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement input = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        root.addChild(input);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime);
        input.addEventListener(UiEventType.TEXT_INPUT, false, event -> {
            TextInputEventData data = (TextInputEventData) event.payload();
            if (data.type() == TextInputEventData.Type.CANCEL) {
                assertThrows(IllegalStateException.class, () -> focus.requestFocus(input));
            }
        });

        assertTrue(focus.requestFocus(input));
        assertTrue(focus.dispatchTextInput(TextInputEventData.composition("かな", 2, 2)));
        assertDoesNotThrow(focus::close);
        assertThrows(IllegalStateException.class, () -> focus.requestFocus(input));

        runtime.close();
        root.close();
    }


    @Test
    void releasesFocusWhenFocusedElementIsDetachedFromItsRoot() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement input = new UiElement().setFocusable(true);
        root.addChild(input);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        List<UiEventType> events = new ArrayList<>();
        input.addEventListener(UiEventType.FOCUS_LOST, false, event -> events.add(event.type()));

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            assertTrue(focus.requestFocus(input));
            root.removeChild(input);
            assertTrue(focus.focused().isEmpty());
            assertEquals(List.of(UiEventType.FOCUS_LOST), events);
            assertFalse(focus.requestFocus(input));
        }

        runtime.close();
        root.close();
        input.close();
    }

    @Test
    void cancelsImeCompositionWhenOwnerIsDetachedFromStillRegisteredRoot() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement input = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        root.addChild(input);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        List<TextInputEventData.Type> events = new ArrayList<>();
        input.addEventListener(UiEventType.TEXT_INPUT, false,
            event -> events.add(((TextInputEventData) event.payload()).type()));

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            assertTrue(focus.requestFocus(input));
            assertTrue(focus.dispatchTextInput(TextInputEventData.composition("かな", 2, 2)));
            root.removeChild(input);
            focus.synchronize();
            assertEquals(List.of(
                TextInputEventData.Type.COMPOSITION_UPDATE,
                TextInputEventData.Type.CANCEL
            ), events);
            assertTrue(focus.focused().isEmpty());
        }

        runtime.close();
        root.close();
        input.close();
    }


    @Test
    void cancelsCompositionAndReleasesFocusWhenInputMovesBetweenRegisteredRoots() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement firstRoot = new UiElement().setHitTestEnabled(false);
        UiElement secondRoot = new UiElement().setHitTestEnabled(false);
        UiElement input = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        firstRoot.addChild(input);
        SpatialNode firstSurface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        SpatialNode secondSurface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        firstSurface.setUiRoot(firstRoot);
        secondSurface.setUiRoot(secondRoot);
        instance.scene().root().addChild(firstSurface).addChild(secondSurface);

        List<TextInputEventData.Type> textEvents = new ArrayList<>();
        List<UiEventType> focusEvents = new ArrayList<>();
        input.addEventListener(UiEventType.TEXT_INPUT, false,
            event -> textEvents.add(((TextInputEventData) event.payload()).type()));
        input.addEventListener(UiEventType.FOCUS_LOST, false,
            event -> focusEvents.add(event.type()));

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            assertTrue(focus.requestFocus(input));
            assertTrue(focus.dispatchTextInput(TextInputEventData.composition("かな", 2, 2)));

            firstRoot.removeChild(input);
            secondRoot.addChild(input);
            focus.synchronize();

            assertEquals(List.of(
                TextInputEventData.Type.COMPOSITION_UPDATE,
                TextInputEventData.Type.CANCEL
            ), textEvents);
            assertTrue(focus.focused().isEmpty());
            assertEquals(List.of(UiEventType.FOCUS_LOST), focusEvents);
            assertFalse(focus.focusedAcceptsTextInput());
            assertTrue(focus.requestFocus(input));
            assertSame(input, focus.focused().orElseThrow());
        }

        runtime.close();
        firstRoot.close();
        secondRoot.close();
    }



    @Test
    void cancelsCompositionWhenAnAncestorBecomesHiddenOrDisabled() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement container = new UiElement();
        UiElement input = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        root.addChild(container);
        container.addChild(input);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        List<TextInputEventData.Type> textEvents = new ArrayList<>();
        List<UiEventType> focusEvents = new ArrayList<>();
        input.addEventListener(UiEventType.TEXT_INPUT, false,
            event -> textEvents.add(((TextInputEventData) event.payload()).type()));
        input.addEventListener(UiEventType.FOCUS_LOST, false,
            event -> focusEvents.add(event.type()));

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            assertTrue(focus.requestFocus(input));
            assertTrue(focus.dispatchTextInput(TextInputEventData.composition("かな", 2, 2)));
            container.setVisible(false);
            focus.synchronize();
            assertTrue(focus.focused().isEmpty());
            assertEquals(List.of(
                TextInputEventData.Type.COMPOSITION_UPDATE,
                TextInputEventData.Type.CANCEL
            ), textEvents);
            assertEquals(List.of(UiEventType.FOCUS_LOST), focusEvents);

            container.setVisible(true);
            assertTrue(focus.requestFocus(input));
            assertTrue(focus.dispatchTextInput(TextInputEventData.composition("入力", 2, 2)));
            container.setEnabled(false);
            focus.synchronize();
            assertTrue(focus.focused().isEmpty());
            assertEquals(List.of(
                TextInputEventData.Type.COMPOSITION_UPDATE,
                TextInputEventData.Type.CANCEL,
                TextInputEventData.Type.COMPOSITION_UPDATE,
                TextInputEventData.Type.CANCEL
            ), textEvents);
            assertEquals(List.of(UiEventType.FOCUS_LOST, UiEventType.FOCUS_LOST), focusEvents);
        }

        runtime.close();
        root.close();
    }



    @Test
    void preservesReentrantFocusRequestWhenStaleOwnerIsLazilyCleared() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement firstRoot = new UiElement().setHitTestEnabled(false);
        UiElement secondRoot = new UiElement().setHitTestEnabled(false);
        UiElement first = new UiElement().setFocusable(true);
        UiElement second = new UiElement().setFocusable(true);
        firstRoot.addChild(first);
        secondRoot.addChild(second);
        SpatialNode firstSurface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        SpatialNode secondSurface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        firstSurface.setUiRoot(firstRoot);
        secondSurface.setUiRoot(secondRoot);
        instance.scene().root().addChild(firstSurface).addChild(secondSurface);

        SpatialRuntimeFocusManager[] holder = new SpatialRuntimeFocusManager[1];
        first.addEventListener(UiEventType.FOCUS_LOST, false, event -> {
            assertTrue(holder[0].requestFocus(second));
        });

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            holder[0] = focus;
            assertTrue(focus.requestFocus(first));
            firstRoot.removeChild(first);

            assertSame(second, focus.focused().orElseThrow());
            assertSame(second, focus.focused().orElseThrow());
        }

        runtime.close();
        firstRoot.close();
        secondRoot.close();
    }



    @Test
    void preservesFocusAndImeCompositionWhenOneOfSeveralSharedSurfacesIsRemoved() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement input = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        root.addChild(input);
        var bounds = new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1);
        SpatialNode firstSurface = new SpatialNode().setSurfaceBounds(bounds)
            .setInteractive(true).setUiRoot(root);
        SpatialNode secondSurface = new SpatialNode().setSurfaceBounds(bounds)
            .setInteractive(true).setUiRoot(root);
        instance.scene().root().addChild(firstSurface).addChild(secondSurface);

        List<TextInputEventData> events = new ArrayList<>();
        input.addEventListener(UiEventType.TEXT_INPUT, false,
            event -> events.add((TextInputEventData) event.payload()));

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            assertTrue(focus.requestFocus(input));
            assertTrue(focus.dispatchTextInput(TextInputEventData.composition("かな", 2, 2)));

            instance.scene().root().removeChild(firstSurface);
            focus.synchronize();

            assertSame(input, focus.focused().orElseThrow());
            assertTrue(focus.focusedAcceptsTextInput());
            assertEquals(1, events.size());
            assertEquals(TextInputEventData.Type.COMPOSITION_UPDATE, events.get(0).type());

            assertTrue(focus.dispatchTextInput(TextInputEventData.committed("仮名")));
            assertEquals(2, events.size());
            assertEquals(TextInputEventData.Type.COMMIT, events.get(1).type());
        }

        runtime.close();
        root.close();
        firstSurface.dispose();
        secondSurface.dispose();
    }



    @Test
    void preservesSharedRootFocusAndImeWhenOneOfItsInstancesIsRemoved() {
        SpatialRuntime runtime = new SpatialRuntime();
        var removedInstance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        var retainedInstance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(2, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement input = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        root.addChild(input);
        var bounds = new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1);
        SpatialNode removedSurface = new SpatialNode().setSurfaceBounds(bounds).setUiRoot(root);
        SpatialNode retainedSurface = new SpatialNode().setSurfaceBounds(bounds).setUiRoot(root);
        removedInstance.scene().root().addChild(removedSurface);
        retainedInstance.scene().root().addChild(retainedSurface);

        List<TextInputEventData> events = new ArrayList<>();
        List<UiEventType> focusEvents = new ArrayList<>();
        input.addEventListener(UiEventType.TEXT_INPUT, false,
            event -> events.add((TextInputEventData) event.payload()));
        input.addEventListener(UiEventType.FOCUS_LOST, false,
            event -> focusEvents.add(event.type()));

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            assertTrue(focus.requestFocus(input));
            assertTrue(focus.dispatchTextInput(TextInputEventData.composition("かな", 2, 2)));

            assertTrue(runtime.removeInstance(removedInstance));
            focus.synchronize();

            assertSame(input, focus.focused().orElseThrow(),
                "the shared root remains registered through the retained instance");
            assertTrue(focus.focusedAcceptsTextInput());
            assertEquals(List.of(TextInputEventData.composition("かな", 2, 2)), events,
                "removing one instance must not cancel a composition owned by the shared root");
            assertTrue(focusEvents.isEmpty());

            assertTrue(focus.dispatchTextInput(TextInputEventData.committed("仮名")));
            assertEquals(List.of(
                TextInputEventData.composition("かな", 2, 2),
                TextInputEventData.committed("仮名")
            ), events);

            assertTrue(runtime.removeInstance(retainedInstance));
            focus.synchronize();
            assertTrue(focus.focused().isEmpty());
            assertEquals(List.of(UiEventType.FOCUS_LOST), focusEvents);
        }

        runtime.close();
        root.close();
        removedSurface.dispose();
        retainedSurface.dispose();
    }


    @Test
    void clearingFocusCancelsImeCompositionAndRejectsTextUntilRefocused() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement input = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        root.addChild(input);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        List<TextInputEventData.Type> textEvents = new ArrayList<>();
        List<UiEventType> focusEvents = new ArrayList<>();
        input.addEventListener(UiEventType.TEXT_INPUT, false,
            event -> textEvents.add(((TextInputEventData) event.payload()).type()));
        input.addEventListener(UiEventType.FOCUS_LOST, false,
            event -> focusEvents.add(event.type()));

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            assertTrue(focus.requestFocus(input));
            assertTrue(focus.dispatchTextInput(TextInputEventData.composition("かな", 2, 2)));

            assertTrue(focus.clearFocus());
            assertTrue(focus.focused().isEmpty());
            assertFalse(focus.focusedAcceptsTextInput());
            assertFalse(focus.dispatchTextInput(TextInputEventData.committed("仮名")));
            assertEquals(List.of(
                TextInputEventData.Type.COMPOSITION_UPDATE,
                TextInputEventData.Type.CANCEL
            ), textEvents);
            assertEquals(List.of(UiEventType.FOCUS_LOST), focusEvents);

            assertTrue(focus.requestFocus(input));
            assertTrue(focus.dispatchTextInput(TextInputEventData.committed("再入力")));
            assertEquals(List.of(
                TextInputEventData.Type.COMPOSITION_UPDATE,
                TextInputEventData.Type.CANCEL,
                TextInputEventData.Type.COMMIT
            ), textEvents);
        }

        runtime.close();
        root.close();
    }


    @Test
    void worldInstanceReplacementCancelsOldImeOwnerAndDoesNotTransferFocus() {
        SpatialRuntime runtime = new SpatialRuntime();
        var oldInstance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement oldRoot = new UiElement().setHitTestEnabled(false);
        UiElement oldInput = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        oldRoot.addChild(oldInput);
        SpatialNode oldSurface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        oldSurface.setUiRoot(oldRoot);
        oldInstance.scene().root().addChild(oldSurface);

        List<TextInputEventData.Type> oldTextEvents = new ArrayList<>();
        List<UiEventType> oldFocusEvents = new ArrayList<>();
        oldInput.addEventListener(UiEventType.TEXT_INPUT, false,
            event -> oldTextEvents.add(((TextInputEventData) event.payload()).type()));
        oldInput.addEventListener(UiEventType.FOCUS_LOST, false,
            event -> oldFocusEvents.add(event.type()));

        UiElement newRoot = new UiElement().setHitTestEnabled(false);
        UiElement newInput = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        newRoot.addChild(newInput);

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            assertTrue(focus.requestFocus(oldInput));
            assertTrue(focus.dispatchTextInput(TextInputEventData.composition("かな", 2, 2)));

            assertTrue(runtime.removeInstance(oldInstance));
            focus.synchronize();

            assertTrue(focus.focused().isEmpty());
            assertFalse(focus.focusedAcceptsTextInput());
            assertEquals(List.of(
                TextInputEventData.Type.COMPOSITION_UPDATE,
                TextInputEventData.Type.CANCEL
            ), oldTextEvents);
            assertEquals(List.of(UiEventType.FOCUS_LOST), oldFocusEvents);
            assertFalse(focus.dispatchTextInput(TextInputEventData.committed("仮名")));

            var newInstance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
            assertEquals(1, runtime.update(PlacementContext.empty()));
            SpatialNode newSurface = new SpatialNode().setSurfaceBounds(
                new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
            newSurface.setUiRoot(newRoot);
            newInstance.scene().root().addChild(newSurface);
            focus.synchronize();

            assertTrue(focus.focused().isEmpty());
            assertFalse(focus.dispatchTextInput(TextInputEventData.committed("新しいワールド")));
            assertTrue(focus.requestFocus(newInput));
            assertTrue(focus.dispatchTextInput(TextInputEventData.committed("新しい入力")));
        }

        runtime.close();
        oldRoot.close();
        newRoot.close();
    }

    @Test
    void focusLossResetsTabTraversalKeyOwnership() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement target = new UiElement().setFocusable(true);
        root.addChild(target);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        var tab = new dev.chunkover.lanthanum.core.ui.event.KeyEventData(
            dev.chunkover.lanthanum.core.ui.event.KeyCode.TAB,
            java.util.Set.of(),
            dev.chunkover.lanthanum.core.ui.event.KeyEventData.KeyLocation.STANDARD,
            false
        );
        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            assertTrue(focus.requestFocus(target));
            assertTrue(focus.dispatchKeyDown(tab));
            assertTrue(focus.clearFocus());
            assertFalse(focus.dispatchKeyUp(tab));
        }

        runtime.close();
        root.close();
    }

    @Test
    void cancelsEverySimultaneouslyPressedKeyWhenFocusMoves() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement first = new UiElement().setFocusable(true);
        UiElement second = new UiElement().setFocusable(true);
        root.addChild(first);
        root.addChild(second);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        List<String> firstEvents = new ArrayList<>();
        List<String> secondEvents = new ArrayList<>();
        for (UiEventType type : List.of(
            UiEventType.KEY_DOWN, UiEventType.KEY_UP, UiEventType.KEY_CANCEL
        )) {
            first.addEventListener(type, false, event -> firstEvents.add(
                type.name() + ":" + ((dev.chunkover.lanthanum.core.ui.event.KeyEventData)
                    event.payload()).key().value()));
            second.addEventListener(type, false, event -> secondEvents.add(
                type.name() + ":" + ((dev.chunkover.lanthanum.core.ui.event.KeyEventData)
                    event.payload()).key().value()));
        }

        var a = new dev.chunkover.lanthanum.core.ui.event.KeyEventData(
            dev.chunkover.lanthanum.core.ui.event.KeyCode.named("KEY_A"),
            java.util.Set.of(dev.chunkover.lanthanum.core.ui.event.KeyModifier.SHIFT),
            dev.chunkover.lanthanum.core.ui.event.KeyEventData.KeyLocation.STANDARD,
            false
        );
        var shift = new dev.chunkover.lanthanum.core.ui.event.KeyEventData(
            dev.chunkover.lanthanum.core.ui.event.KeyCode.named("LEFT_SHIFT"),
            java.util.Set.of(),
            dev.chunkover.lanthanum.core.ui.event.KeyEventData.KeyLocation.LEFT,
            false
        );

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            assertTrue(focus.requestFocus(first));
            assertTrue(focus.dispatchKeyDown(shift));
            assertTrue(focus.dispatchKeyDown(a));
            assertTrue(focus.requestFocus(second));

            assertEquals(List.of(
                "KEY_DOWN:LEFT_SHIFT",
                "KEY_DOWN:KEY_A",
                "KEY_CANCEL:LEFT_SHIFT",
                "KEY_CANCEL:KEY_A"
            ), firstEvents);
            assertTrue(secondEvents.isEmpty());
            assertFalse(focus.dispatchKeyUp(shift));
            assertFalse(focus.dispatchKeyUp(a));

            assertTrue(focus.dispatchKeyDown(a));
            assertTrue(focus.dispatchKeyUp(a));
            assertEquals(List.of("KEY_DOWN:KEY_A", "KEY_UP:KEY_A"), secondEvents);
        }

        runtime.close();
        root.close();
    }

    @Test
    void rejectsReentrantKeyDownDuringFocusCancellation() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement first = new UiElement().setFocusable(true);
        UiElement second = new UiElement().setFocusable(true);
        root.addChild(first);
        root.addChild(second);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        var keyA = new dev.chunkover.lanthanum.core.ui.event.KeyEventData(
            dev.chunkover.lanthanum.core.ui.event.KeyCode.named("KEY_A"),
            java.util.Set.of(),
            dev.chunkover.lanthanum.core.ui.event.KeyEventData.KeyLocation.STANDARD,
            false
        );
        List<UiEventType> events = new ArrayList<>();
        SpatialRuntimeFocusManager[] holder = new SpatialRuntimeFocusManager[1];
        first.addEventListener(UiEventType.KEY_DOWN, false, event -> events.add(event.type()));
        first.addEventListener(UiEventType.KEY_CANCEL, false, event -> {
            events.add(event.type());
            assertFalse(holder[0].dispatchKeyDown(keyA));
        });
        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            holder[0] = focus;
            assertTrue(focus.requestFocus(first));
            assertTrue(focus.dispatchKeyDown(keyA));
            assertTrue(focus.clearFocus());
            assertEquals(List.of(UiEventType.KEY_DOWN, UiEventType.KEY_CANCEL), events);
            assertTrue(focus.requestFocus(second));
            assertTrue(focus.dispatchKeyDown(keyA));
            assertTrue(focus.dispatchKeyUp(keyA));
        }

        runtime.close();
        root.close();
    }


    @Test
    void rejectsOrphanKeyRepeatAfterFocusReturns() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement target = new UiElement().setFocusable(true);
        root.addChild(target);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        var initial = new dev.chunkover.lanthanum.core.ui.event.KeyEventData(
            dev.chunkover.lanthanum.core.ui.event.KeyCode.named("KEY_A"),
            java.util.Set.of(),
            dev.chunkover.lanthanum.core.ui.event.KeyEventData.KeyLocation.STANDARD,
            false
        );
        var repeat = new dev.chunkover.lanthanum.core.ui.event.KeyEventData(
            initial.key(), initial.modifiers(), initial.location(), true
        );
        List<UiEventType> events = new ArrayList<>();
        for (UiEventType type : List.of(UiEventType.KEY_DOWN, UiEventType.KEY_UP, UiEventType.KEY_CANCEL)) {
            target.addEventListener(type, false, event -> events.add(type));
        }

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            assertTrue(focus.requestFocus(target));
            assertFalse(focus.dispatchKeyDown(repeat));
            assertTrue(events.isEmpty());
            assertTrue(focus.dispatchKeyDown(initial));
            assertTrue(focus.dispatchKeyDown(repeat));
            assertTrue(focus.dispatchKeyUp(initial));
            assertEquals(List.of(UiEventType.KEY_DOWN, UiEventType.KEY_DOWN, UiEventType.KEY_UP), events);

            assertTrue(focus.dispatchKeyDown(initial));
            assertTrue(focus.clearFocus());
            assertEquals(UiEventType.KEY_CANCEL, events.get(events.size() - 1));
            assertFalse(focus.dispatchKeyUp(initial));
        }

        runtime.close();
        root.close();
    }



    @Test
    void modifierSnapshotRemainsAvailableAfterHeldModifierIsCancelledOnFocusMove() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement first = new UiElement().setFocusable(true);
        UiElement second = new UiElement().setFocusable(true);
        root.addChild(first);
        root.addChild(second);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        var shift = new dev.chunkover.lanthanum.core.ui.event.KeyEventData(
            dev.chunkover.lanthanum.core.ui.event.KeyCode.named("LEFT_SHIFT"),
            java.util.Set.of(),
            dev.chunkover.lanthanum.core.ui.event.KeyEventData.KeyLocation.LEFT,
            false
        );
        var shiftedA = new dev.chunkover.lanthanum.core.ui.event.KeyEventData(
            dev.chunkover.lanthanum.core.ui.event.KeyCode.named("KEY_A"),
            java.util.Set.of(dev.chunkover.lanthanum.core.ui.event.KeyModifier.SHIFT),
            dev.chunkover.lanthanum.core.ui.event.KeyEventData.KeyLocation.STANDARD,
            false
        );
        List<dev.chunkover.lanthanum.core.ui.event.KeyEventData> secondKeyDowns = new ArrayList<>();
        List<UiEventType> firstEvents = new ArrayList<>();
        first.addEventListener(UiEventType.KEY_DOWN, false, event -> firstEvents.add(event.type()));
        first.addEventListener(UiEventType.KEY_CANCEL, false, event -> firstEvents.add(event.type()));
        second.addEventListener(UiEventType.KEY_DOWN, false, event ->
            secondKeyDowns.add((dev.chunkover.lanthanum.core.ui.event.KeyEventData) event.payload()));

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            assertTrue(focus.requestFocus(first));
            assertTrue(focus.dispatchKeyDown(shift));
            assertTrue(focus.requestFocus(second));
            assertEquals(List.of(UiEventType.KEY_DOWN, UiEventType.KEY_CANCEL), firstEvents);

            assertTrue(focus.dispatchKeyDown(shiftedA));
            assertEquals(1, secondKeyDowns.size());
            assertTrue(secondKeyDowns.get(0).modifiers().contains(
                dev.chunkover.lanthanum.core.ui.event.KeyModifier.SHIFT));
            assertFalse(focus.dispatchKeyUp(shift));
            assertTrue(focus.dispatchKeyUp(shiftedA));
        }

        runtime.close();
        root.close();
    }



    @Test
    void committedTextEndsCompositionWithoutLaterDuplicateCancellation() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement input = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        root.addChild(input);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        List<TextInputEventData> events = new ArrayList<>();
        input.addEventListener(UiEventType.TEXT_INPUT, false,
            event -> events.add((TextInputEventData) event.payload()));

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            assertTrue(focus.requestFocus(input));
            assertTrue(focus.dispatchTextInput(TextInputEventData.composition("かな", 2, 2)));
            assertTrue(focus.dispatchTextInput(TextInputEventData.committed("仮名")));
            assertFalse(focus.dispatchTextInput(TextInputEventData.cancelComposition()));
            assertEquals(List.of(
                TextInputEventData.composition("かな", 2, 2),
                TextInputEventData.committed("仮名")
            ), events);

            assertTrue(focus.dispatchTextInput(TextInputEventData.composition("次", 1, 1)));
            assertTrue(focus.clearFocus());
            assertEquals(4, events.size());
            assertEquals(TextInputEventData.Type.CANCEL, events.get(3).type());
        }

        runtime.close();
        root.close();
    }


    @Test
    void reentrantCompositionStartedDuringCommitRemainsOwnedAfterCommitDispatchReturns() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement input = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        root.addChild(input);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        List<TextInputEventData> events = new ArrayList<>();
        SpatialRuntimeFocusManager[] focusHolder = new SpatialRuntimeFocusManager[1];
        input.addEventListener(UiEventType.TEXT_INPUT, false, event -> {
            TextInputEventData data = (TextInputEventData) event.payload();
            events.add(data);
            if (data.type() == TextInputEventData.Type.COMMIT) {
                assertTrue(focusHolder[0].dispatchTextInput(
                    TextInputEventData.composition("次", 1, 1)));
            }
        });

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            focusHolder[0] = focus;
            assertTrue(focus.requestFocus(input));
            assertTrue(focus.dispatchTextInput(TextInputEventData.composition("かな", 2, 2)));
            assertTrue(focus.dispatchTextInput(TextInputEventData.committed("仮名")));
            assertEquals(List.of(
                TextInputEventData.Type.COMPOSITION_UPDATE,
                TextInputEventData.Type.COMMIT,
                TextInputEventData.Type.COMPOSITION_UPDATE
            ), events.stream().map(TextInputEventData::type).toList());

            assertTrue(focus.clearFocus());
            assertEquals(TextInputEventData.Type.CANCEL, events.get(3).type());
            assertEquals(4, events.size());
        }

        runtime.close();
        root.close();
    }


    @Test
    void commitHandlerMayTransferFocusWithoutCancellingCompletedComposition() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement first = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        UiElement second = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        root.addChild(first).addChild(second);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        List<TextInputEventData.Type> firstEvents = new ArrayList<>();
        List<TextInputEventData.Type> secondEvents = new ArrayList<>();
        SpatialRuntimeFocusManager[] focusHolder = new SpatialRuntimeFocusManager[1];
        first.addEventListener(UiEventType.TEXT_INPUT, false, event -> {
            TextInputEventData data = (TextInputEventData) event.payload();
            firstEvents.add(data.type());
            if (data.type() == TextInputEventData.Type.COMMIT) {
                assertTrue(focusHolder[0].requestFocus(second));
            }
        });
        second.addEventListener(UiEventType.TEXT_INPUT, false,
            event -> secondEvents.add(((TextInputEventData) event.payload()).type()));

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            focusHolder[0] = focus;
            assertTrue(focus.requestFocus(first));
            assertTrue(focus.dispatchTextInput(TextInputEventData.composition("かな", 2, 2)));
            assertTrue(focus.dispatchTextInput(TextInputEventData.committed("仮名")));
            assertSame(second, focus.focused().orElseThrow());
            assertEquals(List.of(
                TextInputEventData.Type.COMPOSITION_UPDATE,
                TextInputEventData.Type.COMMIT
            ), firstEvents);
            assertTrue(secondEvents.isEmpty());
        }

        runtime.close();
        root.close();
    }


    @Test
    void cancelsCompositionBeforeReturningWhenUpdateHandlerDisablesItsOwner() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement input = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        root.addChild(input);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        List<TextInputEventData.Type> events = new ArrayList<>();
        input.addEventListener(UiEventType.TEXT_INPUT, false, event -> {
            TextInputEventData data = (TextInputEventData) event.payload();
            events.add(data.type());
            if (data.type() == TextInputEventData.Type.COMPOSITION_UPDATE) {
                input.setEnabled(false);
            }
        });

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            assertTrue(focus.requestFocus(input));
            assertTrue(focus.dispatchTextInput(TextInputEventData.composition("かな", 2, 2)));
            assertEquals(List.of(
                TextInputEventData.Type.COMPOSITION_UPDATE,
                TextInputEventData.Type.CANCEL
            ), events);
            assertTrue(focus.focused().isEmpty());
            assertFalse(focus.dispatchTextInput(TextInputEventData.committed("仮名")));
        }

        runtime.close();
        root.close();
    }


    @Test
    void revalidatesFocusWhenCommitHandlerDisablesItsOwner() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement input = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        root.addChild(input);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        List<TextInputEventData.Type> events = new ArrayList<>();
        input.addEventListener(UiEventType.TEXT_INPUT, false, event -> {
            TextInputEventData data = (TextInputEventData) event.payload();
            events.add(data.type());
            if (data.type() == TextInputEventData.Type.COMMIT) {
                input.setEnabled(false);
            }
        });

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            assertTrue(focus.requestFocus(input));
            assertTrue(focus.dispatchTextInput(TextInputEventData.composition("かな", 2, 2)));
            assertTrue(focus.dispatchTextInput(TextInputEventData.committed("仮名")));
            assertEquals(List.of(
                TextInputEventData.Type.COMPOSITION_UPDATE,
                TextInputEventData.Type.COMMIT
            ), events);
            assertTrue(focus.focused().isEmpty());
            assertFalse(focus.dispatchTextInput(TextInputEventData.committed("追加")));
            assertEquals(2, events.size());
        }

        runtime.close();
        root.close();
    }


    @Test
    void revalidatesFocusWhenCommitHandlerDisposesItsOwner() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement input = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        root.addChild(input);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        List<TextInputEventData.Type> events = new ArrayList<>();
        input.addEventListener(UiEventType.TEXT_INPUT, false, event -> {
            TextInputEventData data = (TextInputEventData) event.payload();
            events.add(data.type());
            if (data.type() == TextInputEventData.Type.COMMIT) {
                input.close();
            }
        });

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            assertTrue(focus.requestFocus(input));
            assertTrue(focus.dispatchTextInput(TextInputEventData.composition("かな", 2, 2)));
            assertTrue(focus.dispatchTextInput(TextInputEventData.committed("仮名")));
            assertTrue(input.isDisposed());
            assertTrue(focus.focused().isEmpty());
            assertFalse(focus.dispatchTextInput(TextInputEventData.committed("追加")));
            assertEquals(List.of(
                TextInputEventData.Type.COMPOSITION_UPDATE,
                TextInputEventData.Type.COMMIT
            ), events);
        }

        runtime.close();
        root.close();
    }



    @Test
    void rootRemovalContinuesCompositionAndFocusCleanupAfterKeyCancelFailure() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement input = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        root.addChild(input);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        List<TextInputEventData.Type> textEvents = new ArrayList<>();
        List<UiEventType> focusEvents = new ArrayList<>();
        input.addEventListener(UiEventType.TEXT_INPUT, false,
            event -> textEvents.add(((TextInputEventData) event.payload()).type()));
        input.addEventListener(UiEventType.FOCUS_LOST, false,
            event -> focusEvents.add(event.type()));
        input.addEventListener(UiEventType.KEY_CANCEL, false,
            event -> { throw new IllegalStateException("intentional key-cancel failure"); });

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            assertTrue(focus.requestFocus(input));
            var key = new dev.chunkover.lanthanum.core.ui.event.KeyEventData(
                dev.chunkover.lanthanum.core.ui.event.KeyCode.named("KEY_A"), java.util.Set.of(),
                dev.chunkover.lanthanum.core.ui.event.KeyEventData.KeyLocation.STANDARD, false);
            assertTrue(focus.dispatchKeyDown(key));
            assertTrue(focus.dispatchTextInput(TextInputEventData.composition("かな", 2, 2)));

            instance.scene().root().removeChild(surface);
            IllegalStateException failure = assertThrows(
                IllegalStateException.class, focus::synchronize
            );
            assertEquals("intentional key-cancel failure", failure.getMessage());
            assertEquals(List.of(
                TextInputEventData.Type.COMPOSITION_UPDATE,
                TextInputEventData.Type.CANCEL
            ), textEvents);
            assertEquals(List.of(UiEventType.FOCUS_LOST), focusEvents);
            assertTrue(focus.focused().isEmpty());
        }

        runtime.close();
        root.close();
    }


    @Test
    void focusLostDuringRootRemovalCanTransferFocusToRemainingRoot() {
        SpatialRuntime runtime = new SpatialRuntime();
        var removedInstance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        var retainedInstance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(2, runtime.update(PlacementContext.empty()));

        UiElement removedRoot = new UiElement().setHitTestEnabled(false);
        UiElement removedTarget = new UiElement().setFocusable(true);
        removedRoot.addChild(removedTarget);
        SpatialNode removedSurface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        removedSurface.setUiRoot(removedRoot);
        removedInstance.scene().root().addChild(removedSurface);

        UiElement retainedRoot = new UiElement().setHitTestEnabled(false);
        UiElement retainedTarget = new UiElement().setFocusable(true);
        retainedRoot.addChild(retainedTarget);
        SpatialNode retainedSurface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        retainedSurface.setUiRoot(retainedRoot);
        retainedInstance.scene().root().addChild(retainedSurface);

        List<UiEventType> events = new ArrayList<>();
        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            removedTarget.addEventListener(UiEventType.FOCUS_LOST, false, event -> {
                events.add(event.type());
                assertTrue(focus.requestFocus(retainedTarget));
            });
            assertTrue(focus.requestFocus(removedTarget));

            removedInstance.scene().root().removeChild(removedSurface);
            focus.synchronize();

            assertSame(retainedTarget, focus.focused().orElseThrow());
            assertEquals(List.of(UiEventType.FOCUS_LOST), events);
        }

        runtime.close();
        removedRoot.close();
        retainedRoot.close();
    }


    @Test
    void removedRootCanBeReRegisteredDuringItsOldManagersFocusLostCallback() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement target = new UiElement().setFocusable(true);
        root.addChild(target);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        List<UiEventType> events = new ArrayList<>();
        SpatialRuntimeFocusManager[] holder = new SpatialRuntimeFocusManager[1];
        boolean[] reRegistered = { false };
        var key = new dev.chunkover.lanthanum.core.ui.event.KeyEventData(
            dev.chunkover.lanthanum.core.ui.event.KeyCode.named("KEY_A"), java.util.Set.of(),
            dev.chunkover.lanthanum.core.ui.event.KeyEventData.KeyLocation.STANDARD, false);
        target.addEventListener(UiEventType.FOCUS_LOST, false, event -> {
            events.add(event.type());
            if (!reRegistered[0]) {
                reRegistered[0] = true;
                surface.setUiRoot(root);
                assertTrue(holder[0].requestFocus(target));
                assertTrue(holder[0].dispatchKeyDown(key));
            }
        });
        target.addEventListener(UiEventType.FOCUS_GAINED, false,
            event -> events.add(event.type()));

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            holder[0] = focus;
            assertTrue(focus.requestFocus(target));
            events.clear();

            // Removing the UI root retires its current FocusManager. The
            // FOCUS_LOST callback immediately exposes the same root again.
            surface.clearUiRoot();
            focus.synchronize();

            assertSame(target, focus.focused().orElseThrow());
            assertEquals(List.of(
                UiEventType.FOCUS_LOST,
                UiEventType.FOCUS_GAINED
            ), events);

            // The newly created manager owns focus independently of the
            // closed manager whose callback caused the re-registration.
            assertTrue(focus.clearFocus());
            assertTrue(focus.focused().isEmpty());
            assertEquals(List.of(
                UiEventType.FOCUS_LOST,
                UiEventType.FOCUS_GAINED,
                UiEventType.FOCUS_LOST
            ), events);
        }

        runtime.close();
        root.close();
    }


    @Test
    void compositionStartedAfterRootReregistrationSurvivesOldManagerTeardown() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement target = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        root.addChild(target);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        List<String> events = new ArrayList<>();
        SpatialRuntimeFocusManager[] holder = new SpatialRuntimeFocusManager[1];
        boolean[] reRegisterDuringTeardown = { false };
        target.addEventListener(UiEventType.TEXT_INPUT, false, event -> {
            TextInputEventData data = (TextInputEventData) event.payload();
            events.add("text:" + data.type());
        });
        target.addEventListener(UiEventType.FOCUS_LOST, false, event -> {
            events.add("focus-lost");
            if (reRegisterDuringTeardown[0]) {
                reRegisterDuringTeardown[0] = false;
                surface.setUiRoot(root);
                assertTrue(holder[0].requestFocus(target));
                assertTrue(holder[0].dispatchTextInput(
                    TextInputEventData.composition("新", 1, 1)
                ));
            }
        });
        target.addEventListener(UiEventType.FOCUS_GAINED, false,
            event -> events.add("focus-gained"));

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            holder[0] = focus;
            assertTrue(focus.requestFocus(target));
            assertTrue(focus.dispatchTextInput(TextInputEventData.composition("旧", 1, 1)));
            events.clear();
            reRegisterDuringTeardown[0] = true;

            surface.clearUiRoot();
            focus.synchronize();

            assertSame(target, focus.focused().orElseThrow());
            assertEquals(List.of(
                "text:CANCEL",
                "focus-lost",
                "focus-gained",
                "text:COMPOSITION_UPDATE"
            ), events);

            events.clear();
            assertTrue(focus.clearFocus());
            assertEquals(List.of(
                "text:CANCEL",
                "focus-lost"
            ), events);
        }

        runtime.close();
        root.close();
    }


    @Test
    void recreatedSpatialInstanceCanReacquireSharedRootDuringFocusTeardown() {
        SpatialRuntime runtime = new SpatialRuntime();
        var originalInstance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement input = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        root.addChild(input);
        var bounds = new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1);
        SpatialNode originalSurface = new SpatialNode().setSurfaceBounds(bounds).setUiRoot(root);
        originalInstance.scene().root().addChild(originalSurface);

        List<String> events = new ArrayList<>();
        SpatialRuntimeFocusManager[] holder = new SpatialRuntimeFocusManager[1];
        boolean[] recreateDuringTeardown = { false };
        input.addEventListener(UiEventType.TEXT_INPUT, false, event -> {
            TextInputEventData data = (TextInputEventData) event.payload();
            events.add("text:" + data.type());
        });
        input.addEventListener(UiEventType.FOCUS_LOST, false, event -> {
            events.add("focus-lost");
            if (!recreateDuringTeardown[0]) return;
            recreateDuringTeardown[0] = false;

            var replacement = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
            assertEquals(1, runtime.update(PlacementContext.empty()));
            SpatialNode replacementSurface = new SpatialNode().setSurfaceBounds(bounds).setUiRoot(root);
            replacement.scene().root().addChild(replacementSurface);
            assertTrue(holder[0].requestFocus(input));
            assertTrue(holder[0].dispatchTextInput(
                TextInputEventData.composition("新", 1, 1)
            ));
        });
        input.addEventListener(UiEventType.FOCUS_GAINED, false,
            event -> events.add("focus-gained"));

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            holder[0] = focus;
            assertTrue(focus.requestFocus(input));
            assertTrue(focus.dispatchTextInput(TextInputEventData.composition("旧", 1, 1)));
            events.clear();
            recreateDuringTeardown[0] = true;

            // Disposing the last instance removes its scene tree. The old
            // manager's focus-loss callback builds a replacement scene that
            // exposes the same UI root and immediately reacquires ownership.
            assertTrue(runtime.removeInstance(originalInstance));
            focus.synchronize();

            assertSame(input, focus.focused().orElseThrow());
            assertTrue(focus.focusedAcceptsTextInput());
            assertEquals(List.of(
                "text:CANCEL",
                "focus-lost",
                "focus-gained",
                "text:COMPOSITION_UPDATE"
            ), events);

            events.clear();
            assertTrue(focus.clearFocus());
            assertEquals(List.of("text:CANCEL", "focus-lost"), events);
        }

        runtime.close();
        root.close();
    }


    @Test
    void keyPressedDuringReregisteredRootFocusGainSurvivesOldManagerTeardown() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement target = new UiElement().setFocusable(true);
        root.addChild(target);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        var key = new dev.chunkover.lanthanum.core.ui.event.KeyEventData(
            dev.chunkover.lanthanum.core.ui.event.KeyCode.named("KEY_A"), java.util.Set.of(),
            dev.chunkover.lanthanum.core.ui.event.KeyEventData.KeyLocation.STANDARD, false);
        List<UiEventType> events = new ArrayList<>();
        SpatialRuntimeFocusManager[] holder = new SpatialRuntimeFocusManager[1];
        boolean[] reRegistered = { false };

        target.addEventListener(UiEventType.KEY_DOWN, false, event -> events.add(event.type()));
        target.addEventListener(UiEventType.KEY_CANCEL, false, event -> events.add(event.type()));
        target.addEventListener(UiEventType.KEY_UP, false, event -> events.add(event.type()));
        target.addEventListener(UiEventType.FOCUS_GAINED, false,
            event -> events.add(event.type()));
        target.addEventListener(UiEventType.FOCUS_LOST, false, event -> {
            events.add(event.type());
            if (!reRegistered[0]) {
                reRegistered[0] = true;
                surface.setUiRoot(root);
                assertTrue(holder[0].requestFocus(target));
                assertTrue(holder[0].dispatchKeyDown(key));
            }
        });

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            holder[0] = focus;
            assertTrue(focus.requestFocus(target));
            assertTrue(focus.dispatchKeyDown(key));
            events.clear();

            surface.clearUiRoot();
            focus.synchronize();

            assertSame(target, focus.focused().orElseThrow());
            assertEquals(List.of(
                UiEventType.KEY_CANCEL,
                UiEventType.FOCUS_LOST,
                UiEventType.FOCUS_GAINED,
                UiEventType.KEY_DOWN
            ), events);

            assertTrue(focus.dispatchKeyUp(key));
            assertEquals(UiEventType.KEY_UP, events.get(events.size() - 1));
        }

        runtime.close();
        root.close();
    }

    @Test
    void unavailablePlacementRetiresFocusAndCompositionUntilExplicitRefocus() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new dev.chunkover.lanthanum.core.placement.EntityAnchoredPlacement(
            "test:anchor", Transform3.IDENTITY));
        var available = new dev.chunkover.lanthanum.core.placement.PlacementContext(
            java.util.Optional.empty(), java.util.Map.of("test:anchor", Transform3.IDENTITY));
        assertEquals(1, runtime.update(available));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement input = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        root.addChild(input);
        SpatialNode surface = new SpatialNode().setSurfaceBounds(
            new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1));
        surface.setUiRoot(root);
        instance.scene().root().addChild(surface);

        List<String> events = new ArrayList<>();
        input.addEventListener(UiEventType.TEXT_INPUT, false, event -> {
            var data = (TextInputEventData) event.payload();
            events.add("text:" + data.type());
        });
        input.addEventListener(UiEventType.FOCUS_LOST, false, event -> events.add("focus-lost"));

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            assertTrue(focus.requestFocus(input));
            assertTrue(focus.dispatchTextInput(TextInputEventData.composition("かな", 2, 2)));
            assertTrue(focus.focusedAcceptsTextInput());
            events.clear();

            assertEquals(0, runtime.update(PlacementContext.empty()));
            assertFalse(instance.isAvailable());
            focus.synchronize();

            assertTrue(focus.focused().isEmpty());
            assertFalse(focus.focusedAcceptsTextInput());
            assertEquals(List.of("text:CANCEL", "focus-lost"), events);

            assertEquals(1, runtime.update(available));
            assertTrue(instance.isAvailable());
            focus.synchronize();
            assertTrue(focus.focused().isEmpty(),
                "restoring an anchor must not silently restore keyboard focus");
            assertFalse(focus.dispatchTextInput(TextInputEventData.committed("入力")));

            assertTrue(focus.requestFocus(input));
            assertTrue(focus.focusedAcceptsTextInput());
        }

        runtime.close();
        root.close();
    }

    @Test
    void sharedRootRemainsFocusedWhileAnyExposingInstanceIsAvailable() {
        SpatialRuntime runtime = new SpatialRuntime();
        var first = runtime.createInstance(new dev.chunkover.lanthanum.core.placement.EntityAnchoredPlacement(
            "test:first", Transform3.IDENTITY));
        var second = runtime.createInstance(new dev.chunkover.lanthanum.core.placement.EntityAnchoredPlacement(
            "test:second", Transform3.IDENTITY));
        var bothAvailable = new dev.chunkover.lanthanum.core.placement.PlacementContext(
            java.util.Optional.empty(),
            java.util.Map.of("test:first", Transform3.IDENTITY, "test:second", Transform3.IDENTITY));
        assertEquals(2, runtime.update(bothAvailable));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement input = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        root.addChild(input);
        var bounds = new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1);
        SpatialNode firstSurface = new SpatialNode().setSurfaceBounds(bounds)
            .setInteractive(true).setUiRoot(root);
        SpatialNode secondSurface = new SpatialNode().setSurfaceBounds(bounds)
            .setInteractive(true).setUiRoot(root);
        first.scene().root().addChild(firstSurface);
        second.scene().root().addChild(secondSurface);

        List<String> events = new ArrayList<>();
        input.addEventListener(UiEventType.TEXT_INPUT, false, event ->
            events.add("text:" + ((TextInputEventData) event.payload()).type()));
        input.addEventListener(UiEventType.FOCUS_LOST, false, event -> events.add("focus-lost"));

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            assertTrue(focus.requestFocus(input));
            assertTrue(focus.dispatchTextInput(TextInputEventData.composition("共有", 2, 2)));
            events.clear();

            var firstUnavailable = new dev.chunkover.lanthanum.core.placement.PlacementContext(
                java.util.Optional.empty(), java.util.Map.of("test:second", Transform3.IDENTITY));
            assertEquals(1, runtime.update(firstUnavailable));
            focus.synchronize();

            assertSame(input, focus.focused().orElseThrow(),
                "the still-available instance continues exposing the shared focus root");
            assertTrue(focus.focusedAcceptsTextInput());
            assertTrue(focus.dispatchTextInput(TextInputEventData.committed("共有入力")));
            assertEquals(List.of("text:COMMIT"), events);

            events.clear();
            assertEquals(0, runtime.update(PlacementContext.empty()));
            focus.synchronize();

            assertTrue(focus.focused().isEmpty(),
                "the final unavailable instance retires the shared focus root");
            assertEquals(List.of("focus-lost"), events);
        }

        runtime.close();
        root.close();
    }

    @Test
    void sharedRootFocusSurvivesOneSurfaceUnregisteringWithinAnInstance() {
        SpatialRuntime runtime = new SpatialRuntime();
        var instance = runtime.createInstance(new WorldPlacement(Transform3.IDENTITY));
        assertEquals(1, runtime.update(PlacementContext.empty()));

        UiElement root = new UiElement().setHitTestEnabled(false);
        UiElement input = new UiElement().setFocusable(true).setAcceptsTextInput(true);
        root.addChild(input);
        var bounds = new dev.chunkover.lanthanum.core.geometry.Bounds2(-1, -1, 1, 1);
        SpatialNode firstSurface = new SpatialNode().setSurfaceBounds(bounds)
            .setInteractive(true).setUiRoot(root);
        SpatialNode secondSurface = new SpatialNode().setSurfaceBounds(bounds)
            .setInteractive(true).setUiRoot(root);
        secondSurface.setLocalTransform(new Transform3(
            new dev.chunkover.lanthanum.core.math.Vec3(3, 0, 0),
            dev.chunkover.lanthanum.core.math.Quaternion.IDENTITY,
            dev.chunkover.lanthanum.core.math.Vec3.ONE));
        instance.scene().root().addChild(firstSurface).addChild(secondSurface);

        List<String> events = new ArrayList<>();
        input.addEventListener(UiEventType.TEXT_INPUT, false, event ->
            events.add("text:" + ((TextInputEventData) event.payload()).type()));
        input.addEventListener(UiEventType.FOCUS_LOST, false,
            event -> events.add("focus-lost"));

        try (SpatialRuntimeFocusManager focus = new SpatialRuntimeFocusManager(runtime)) {
            assertTrue(focus.requestFocus(input));
            assertTrue(focus.dispatchTextInput(TextInputEventData.composition("共有", 2, 2)));
            events.clear();

            firstSurface.clearUiRoot();
            focus.synchronize();

            assertSame(input, focus.focused().orElseThrow(),
                "the second surface still exposes the same focus root");
            assertTrue(focus.focusedAcceptsTextInput());
            assertTrue(focus.dispatchTextInput(TextInputEventData.committed("継続")));
            assertEquals(List.of("text:COMMIT"), events);

            // A commit ends the previous composition. Start a fresh pre-edit
            // sequence so final-surface removal can verify cancellation.
            events.clear();
            assertTrue(focus.dispatchTextInput(TextInputEventData.composition("再開", 2, 2)));
            assertEquals(List.of("text:COMPOSITION_UPDATE"), events);

            events.clear();
            secondSurface.clearUiRoot();
            focus.synchronize();

            assertTrue(focus.focused().isEmpty(),
                "removing the final surface releases the shared focus root");
            assertEquals(List.of("text:CANCEL", "focus-lost"), events);
        }

        runtime.close();
        root.close();
    }

}
