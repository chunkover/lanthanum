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

    @Test
    void sharedHoverTargetTracksEnterAndExitIndependentlyPerPointer() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 60))
            .setHitTestEnabled(false);
        UiElement shared = new UiElement().setBounds(new Bounds2(0, 0, 80, 40));
        root.addChild(shared);

        try (UiPointerRouter router = new UiPointerRouter()) {
            List<String> events = new ArrayList<>();
            shared.addEventListener(UiEventType.POINTER_ENTER, false, event -> {
                PointerEventData data = (PointerEventData) event.payload();
                events.add("ENTER:" + data.pointerId());
            });
            shared.addEventListener(UiEventType.POINTER_EXIT, false, event -> {
                PointerEventData data = (PointerEventData) event.payload();
                events.add("EXIT:" + data.pointerId());
            });

            router.move(root, PointerEventData.position(951, 10, 10));
            router.move(root, PointerEventData.position(952, 10, 10));
            router.move(root, PointerEventData.position(951, 90, 50));
            assertEquals(List.of("ENTER:951", "ENTER:952", "EXIT:951"), events);

            router.move(root, PointerEventData.position(952, 90, 50));
            assertEquals(List.of(
                "ENTER:951", "ENTER:952", "EXIT:951", "EXIT:952"
            ), events);

            root.close();
        }
    }

    @Test
    void throwingExitForOnePointerDoesNotRetireAnotherPointersHover() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 60))
            .setHitTestEnabled(false);
        UiElement shared = new UiElement().setBounds(new Bounds2(0, 0, 80, 40));
        root.addChild(shared);

        try (UiPointerRouter router = new UiPointerRouter()) {
            List<String> events = new ArrayList<>();
            shared.addEventListener(UiEventType.POINTER_EXIT, false, event -> {
                PointerEventData data = (PointerEventData) event.payload();
                events.add("EXIT:" + data.pointerId());
                if (data.pointerId() == 961) {
                    throw new IllegalStateException("pointer 961 exit failure");
                }
            });

            router.move(root, PointerEventData.position(961, 10, 10));
            router.move(root, PointerEventData.position(962, 10, 10));

            assertThrows(IllegalStateException.class, () -> router.cancel(961));
            router.move(root, PointerEventData.position(962, 90, 50));

            assertEquals(List.of("EXIT:961", "EXIT:962"), events);
            root.close();
        }
    }

    @Test
    void closeRejectsCrossPointerReentrantInputAndStillCancelsSnapshot() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 60))
            .setHitTestEnabled(false);
        UiElement shared = new UiElement().setBounds(new Bounds2(0, 0, 80, 40));
        root.addChild(shared);

        UiPointerRouter router = new UiPointerRouter();
        List<String> events = new ArrayList<>();
        shared.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            PointerEventData data = (PointerEventData) event.payload();
            events.add("CANCEL:" + data.pointerId());
            if (data.pointerId() == 971) {
                assertThrows(IllegalStateException.class, () -> router.press(root,
                    PointerEventData.button(972, 10, 10, PointerButton.SECONDARY)));
                events.add("REENTRANT_REJECTED:972");
            }
        });

        router.press(root, PointerEventData.button(971, 10, 10, PointerButton.PRIMARY));
        router.press(root, PointerEventData.button(972, 10, 10, PointerButton.PRIMARY));

        router.close();

        assertEquals(List.of(
            "CANCEL:971", "REENTRANT_REJECTED:972", "CANCEL:972"
        ), events);
        assertThrows(IllegalStateException.class, () -> router.move(root,
            PointerEventData.position(973, 10, 10)));
        root.close();
    }

    @Test
    void sharedTargetRemovalByOnePointerCancelsEachPressOnItsNextSample() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 60))
            .setHitTestEnabled(false);
        UiElement shared = new UiElement().setBounds(new Bounds2(0, 0, 80, 40));
        root.addChild(shared);

        try (UiPointerRouter router = new UiPointerRouter()) {
            List<String> events = new ArrayList<>();
            shared.addEventListener(UiEventType.POINTER_DOWN, false, event -> {
                PointerEventData data = (PointerEventData) event.payload();
                events.add("DOWN:" + data.pointerId());
            });
            shared.addEventListener(UiEventType.POINTER_MOVE, false, event -> {
                PointerEventData data = (PointerEventData) event.payload();
                events.add("MOVE:" + data.pointerId());
                if (data.pointerId() == 981) root.removeChild(shared);
            });
            shared.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
                PointerEventData data = (PointerEventData) event.payload();
                events.add("CANCEL:" + data.pointerId());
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
                981, 10, 10, PointerButton.PRIMARY));
            router.press(root, PointerEventData.button(
                982, 10, 10, PointerButton.PRIMARY));

            router.move(root, PointerEventData.position(981, 12, 10));
            assertEquals(List.of(
                "DOWN:981", "DOWN:982", "MOVE:981", "CANCEL:981"
            ), events);

            // The first pointer's callback mutates the shared tree, but cannot
            // directly retire another pointer's independently owned press.
            // Pointer 982 reconciles that invalidation on its next input.
            router.release(root, PointerEventData.button(
                982, 12, 10, PointerButton.PRIMARY));

            assertEquals(List.of(
                "DOWN:981", "DOWN:982", "MOVE:981",
                "CANCEL:981", "CANCEL:982"
            ), events);

            root.close();
        }
    }

    @Test
    void hoverCallbacksCanReenterAnotherPointersHoverWithoutCrossingState() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 200, 60))
            .setHitTestEnabled(false);
        UiElement targetA = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement targetB = new UiElement().setBounds(new Bounds2(60, 0, 100, 40));
        root.addChild(targetA).addChild(targetB);

        try (UiPointerRouter router = new UiPointerRouter()) {
            List<String> events = new ArrayList<>();
            targetA.addEventListener(UiEventType.POINTER_ENTER, false, event -> {
                events.add("ENTER:A");
                router.move(root, PointerEventData.position(992, 150, 50));
            });
            targetA.addEventListener(UiEventType.POINTER_EXIT, false, event -> {
                events.add("EXIT:A");
                router.move(root, PointerEventData.position(992, 150, 50));
            });
            targetB.addEventListener(UiEventType.POINTER_ENTER, false,
                event -> events.add("ENTER:B"));
            targetB.addEventListener(UiEventType.POINTER_EXIT, false,
                event -> events.add("EXIT:B"));

            router.move(root, PointerEventData.position(992, 70, 10));
            assertEquals(List.of("ENTER:B"), events);

            router.move(root, PointerEventData.position(991, 10, 10));
            assertEquals(List.of("ENTER:B", "ENTER:A", "EXIT:B"), events);

            // Re-enter B, then make A leave. A's EXIT callback performs a
            // nested move for B; it must not overwrite A's transition.
            router.move(root, PointerEventData.position(992, 70, 10));
            events.clear();
            router.move(root, PointerEventData.position(991, 150, 50));
            assertEquals(List.of("EXIT:A", "EXIT:B"), events);

            root.close();
        }
    }

    @Test
    void removingSharedHoverTargetRetiresEachPointersHoverOnItsNextSample() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 60))
            .setHitTestEnabled(false);
        UiElement shared = new UiElement().setBounds(new Bounds2(0, 0, 80, 40));
        root.addChild(shared);

        try (UiPointerRouter router = new UiPointerRouter()) {
            List<String> events = new ArrayList<>();
            shared.addEventListener(UiEventType.POINTER_ENTER, false, event -> {
                PointerEventData data = (PointerEventData) event.payload();
                events.add("ENTER:" + data.pointerId());
            });
            shared.addEventListener(UiEventType.POINTER_EXIT, false, event -> {
                PointerEventData data = (PointerEventData) event.payload();
                events.add("EXIT:" + data.pointerId());
            });
            int[] pointerAMoveCount = {0};
            shared.addEventListener(UiEventType.POINTER_MOVE, false, event -> {
                PointerEventData data = (PointerEventData) event.payload();
                if (data.pointerId() == 993 && ++pointerAMoveCount[0] == 2) {
                    events.add("REMOVE:993");
                    root.removeChild(shared);
                }
            });

            router.move(root, PointerEventData.position(993, 10, 10));
            router.move(root, PointerEventData.position(994, 10, 10));
            assertEquals(List.of("ENTER:993", "ENTER:994"), events);

            router.move(root, PointerEventData.position(993, 12, 10));
            assertEquals(List.of("ENTER:993", "ENTER:994", "REMOVE:993"), events);

            // Removing the shared node does not mutate another pointer's
            // independently-owned hover state. Each pointer retires it when
            // that pointer next supplies an input sample.
            router.move(root, PointerEventData.position(994, 90, 50));
            assertEquals(List.of(
                "ENTER:993", "ENTER:994", "REMOVE:993", "EXIT:994"
            ), events);

            router.move(root, PointerEventData.position(993, 90, 50));
            assertEquals(List.of(
                "ENTER:993", "ENTER:994", "REMOVE:993",
                "EXIT:994", "EXIT:993"
            ), events);

            root.close();
        }
    }

    @Test
    void scrollMutationDoesNotRetireAnotherPointersSharedHover() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 60))
            .setHitTestEnabled(false);
        UiElement shared = new UiElement().setBounds(new Bounds2(0, 0, 80, 40));
        root.addChild(shared);

        try (UiPointerRouter router = new UiPointerRouter()) {
            List<String> events = new ArrayList<>();
            shared.addEventListener(UiEventType.POINTER_ENTER, false, event -> {
                PointerEventData data = (PointerEventData) event.payload();
                events.add("ENTER:" + data.pointerId());
            });
            shared.addEventListener(UiEventType.POINTER_EXIT, false, event -> {
                PointerEventData data = (PointerEventData) event.payload();
                events.add("EXIT:" + data.pointerId());
            });
            shared.addEventListener(UiEventType.SCROLL, false, event -> {
                PointerEventData data = (PointerEventData) event.payload();
                events.add("SCROLL:" + data.pointerId());
                if (data.pointerId() == 995) root.removeChild(shared);
            });

            router.move(root, PointerEventData.position(995, 10, 10));
            router.move(root, PointerEventData.position(996, 10, 10));
            assertEquals(List.of("ENTER:995", "ENTER:996"), events);

            assertTrue(router.scroll(root, PointerEventData.scroll(995, 10, 10, 0, 1))
                .isEmpty());
            assertEquals(List.of(
                "ENTER:995", "ENTER:996", "SCROLL:995"
            ), events);

            // Scroll invalidates the shared node during user code. Neither
            // pointer's hover is retired by the other pointer's callback;
            // each emits EXIT when it next supplies an input sample.
            router.move(root, PointerEventData.position(996, 90, 50));
            router.move(root, PointerEventData.position(995, 90, 50));
            assertEquals(List.of(
                "ENTER:995", "ENTER:996", "SCROLL:995",
                "EXIT:996", "EXIT:995"
            ), events);

            root.close();
        }
    }

    @Test
    void downCallbackRemovingSharedTargetCancelsEachPointersPressOnItsNextSample() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 60))
            .setHitTestEnabled(false);
        UiElement shared = new UiElement().setBounds(new Bounds2(0, 0, 80, 40));
        root.addChild(shared);

        try (UiPointerRouter router = new UiPointerRouter()) {
            List<String> events = new ArrayList<>();
            shared.addEventListener(UiEventType.POINTER_DOWN, false, event -> {
                PointerEventData data = (PointerEventData) event.payload();
                events.add("DOWN:" + data.pointerId());
                if (data.pointerId() == 997) {
                    events.add("REMOVE:997");
                    root.removeChild(shared);
                }
            });
            shared.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
                PointerEventData data = (PointerEventData) event.payload();
                events.add("CANCEL:" + data.pointerId());
            });
            shared.addEventListener(UiEventType.POINTER_UP, false, event -> {
                PointerEventData data = (PointerEventData) event.payload();
                events.add("UP:" + data.pointerId());
            });
            shared.addEventListener(UiEventType.CLICK, false, event -> {
                PointerEventData data = (PointerEventData) event.payload();
                events.add("CLICK:" + data.pointerId());
            });

            assertEquals(java.util.Optional.of(shared), router.press(root,
                PointerEventData.button(998, 10, 10, PointerButton.PRIMARY)));
            // The second pointer's DOWN callback removes the shared target.
            // Its own press is reconciled before press() returns, while the
            // first pointer's independent press remains until its next sample.
            assertTrue(router.press(root, PointerEventData.button(
                997, 10, 10, PointerButton.PRIMARY)).isEmpty());

            assertEquals(List.of(
                "DOWN:998", "DOWN:997", "REMOVE:997", "CANCEL:997"
            ), events);

            assertTrue(router.release(root, PointerEventData.button(
                998, 10, 10, PointerButton.PRIMARY)).isEmpty());
            assertTrue(router.release(root, PointerEventData.button(
                997, 10, 10, PointerButton.PRIMARY)).isEmpty());

            assertEquals(List.of(
                "DOWN:998", "DOWN:997", "REMOVE:997",
                "CANCEL:997", "CANCEL:998"
            ), events);

            root.close();
        }
    }

    @Test
    void downCallbackReplacingSameButtonPressPreservesOnlyReentrantPress() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 60))
            .setHitTestEnabled(false);
        UiElement shared = new UiElement().setBounds(new Bounds2(0, 0, 80, 40));
        root.addChild(shared);

        try (UiPointerRouter router = new UiPointerRouter()) {
            List<String> events = new ArrayList<>();
            List<java.util.Optional<UiElement>> nestedResults = new ArrayList<>();
            int[] downCount = {0};
            shared.addEventListener(UiEventType.POINTER_DOWN, false, event -> {
                events.add("DOWN");
                if (++downCount[0] == 1) {
                    nestedResults.add(router.press(root, PointerEventData.button(
                        999, 10, 10, PointerButton.PRIMARY)));
                }
            });
            shared.addEventListener(UiEventType.POINTER_CANCEL, false,
                event -> events.add("CANCEL"));
            shared.addEventListener(UiEventType.POINTER_UP, false,
                event -> events.add("UP"));
            shared.addEventListener(UiEventType.CLICK, false,
                event -> events.add("CLICK"));

            // The nested press replaces the in-flight outer press. The outer
            // call must not report its stale target or retire the replacement.
            assertTrue(router.press(root, PointerEventData.button(
                999, 10, 10, PointerButton.PRIMARY)).isEmpty());
            assertEquals(List.of(java.util.Optional.of(shared)), nestedResults);
            assertEquals(List.of("DOWN", "CANCEL", "DOWN"), events);

            assertEquals(java.util.Optional.of(shared), router.release(root,
                PointerEventData.button(999, 10, 10, PointerButton.PRIMARY)));
            assertEquals(List.of("DOWN", "CANCEL", "DOWN", "UP", "CLICK"), events);

            root.close();
        }
    }


    @Test
    void downCallbackCancellingPointerRetiresOuterPressBeforeReturning() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 60))
            .setHitTestEnabled(false);
        UiElement shared = new UiElement().setBounds(new Bounds2(0, 0, 80, 40));
        root.addChild(shared);

        try (UiPointerRouter router = new UiPointerRouter()) {
            List<String> events = new ArrayList<>();
            boolean[] cancelOnFirstDown = {true};
            shared.addEventListener(UiEventType.POINTER_DOWN, false, event -> {
                events.add("DOWN");
                if (cancelOnFirstDown[0]) {
                    cancelOnFirstDown[0] = false;
                    assertTrue(router.cancel(1000));
                }
            });
            shared.addEventListener(UiEventType.POINTER_CANCEL, false,
                event -> events.add("CANCEL"));
            shared.addEventListener(UiEventType.POINTER_UP, false,
                event -> events.add("UP"));
            shared.addEventListener(UiEventType.CLICK, false,
                event -> events.add("CLICK"));

            // Cancellation from DOWN removes the in-flight pointer state.
            assertTrue(router.press(root, PointerEventData.button(
                1000, 10, 10, PointerButton.PRIMARY)).isEmpty());
            assertEquals(List.of("DOWN", "CANCEL"), events);

            // A later sample starts a fresh state and completes normally.
            assertEquals(java.util.Optional.of(shared), router.press(root,
                PointerEventData.button(1000, 10, 10, PointerButton.PRIMARY)));
            assertEquals(java.util.Optional.of(shared), router.release(root,
                PointerEventData.button(1000, 10, 10, PointerButton.PRIMARY)));
            assertEquals(List.of("DOWN", "CANCEL", "DOWN", "UP", "CLICK"), events);

            root.close();
        }
    }


    @Test
    void invalidPressCancellationCanReentrantlyEstablishAnotherButtonPress() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 160, 60))
            .setHitTestEnabled(false);
        UiElement invalidated = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement replacement = new UiElement().setBounds(new Bounds2(60, 0, 100, 40));
        root.addChild(invalidated).addChild(replacement);

        try (UiPointerRouter router = new UiPointerRouter()) {
            List<String> events = new ArrayList<>();
            invalidated.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
                events.add("CANCEL:PRIMARY");
                // The cancellation callback starts an independent button
                // press in the same pointer session. The outer reconciliation
                // must preserve this newly-created, valid press.
                assertEquals(java.util.Optional.of(replacement), router.press(root,
                    PointerEventData.button(1001, 70, 10, PointerButton.SECONDARY)));
            });
            replacement.addEventListener(UiEventType.POINTER_DOWN, false,
                event -> events.add("DOWN:SECONDARY"));
            replacement.addEventListener(UiEventType.POINTER_UP, false,
                event -> events.add("UP:SECONDARY"));
            replacement.addEventListener(UiEventType.CLICK, false,
                event -> events.add("CLICK:SECONDARY"));

            assertEquals(java.util.Optional.of(invalidated), router.press(root,
                PointerEventData.button(1001, 10, 10, PointerButton.PRIMARY)));
            root.removeChild(invalidated);

            // Reconciliation cancels the stale primary press. Its listener
            // creates a valid secondary press, which must remain routable.
            assertEquals(java.util.Optional.of(replacement), router.move(root,
                PointerEventData.position(1001, 70, 10)));
            assertEquals(List.of(
                "CANCEL:PRIMARY", "DOWN:SECONDARY"
            ), events);

            assertEquals(java.util.Optional.of(replacement), router.release(root,
                PointerEventData.button(1001, 70, 10, PointerButton.SECONDARY)));
            assertEquals(List.of(
                "CANCEL:PRIMARY", "DOWN:SECONDARY",
                "UP:SECONDARY", "CLICK:SECONDARY"
            ), events);

            root.close();
        }
    }


    @Test
    void invalidPressCancellationRetiresCaptureInvalidatedReentrantly() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 200, 60))
            .setHitTestEnabled(false);
        UiElement invalidated = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement replacement = new UiElement().setBounds(new Bounds2(60, 0, 100, 40));
        UiElement captureTarget = new UiElement().setBounds(new Bounds2(120, 0, 160, 40));
        root.addChild(invalidated).addChild(replacement).addChild(captureTarget);

        try (UiPointerRouter router = new UiPointerRouter()) {
            List<String> events = new ArrayList<>();
            invalidated.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
                events.add("CANCEL:PRIMARY");
                assertTrue(router.capturePointer(1002, captureTarget));
                root.removeChild(captureTarget);
            });
            captureTarget.addEventListener(UiEventType.POINTER_CANCEL, false,
                event -> events.add("CANCEL:CAPTURE"));
            replacement.addEventListener(UiEventType.POINTER_UP, false,
                event -> events.add("UP:SECONDARY"));
            replacement.addEventListener(UiEventType.CLICK, false,
                event -> events.add("CLICK:SECONDARY"));

            assertEquals(java.util.Optional.of(replacement), router.press(root,
                PointerEventData.button(1002, 70, 10, PointerButton.SECONDARY)));
            assertEquals(java.util.Optional.of(invalidated), router.press(root,
                PointerEventData.button(1002, 10, 10, PointerButton.PRIMARY)));
            root.removeChild(invalidated);

            assertEquals(java.util.Optional.of(replacement), router.move(root,
                PointerEventData.position(1002, 70, 10)));
            assertEquals(List.of("CANCEL:PRIMARY", "CANCEL:CAPTURE"), events);

            assertEquals(java.util.Optional.of(replacement), router.release(root,
                PointerEventData.button(1002, 70, 10, PointerButton.SECONDARY)));
            assertEquals(List.of(
                "CANCEL:PRIMARY", "CANCEL:CAPTURE",
                "UP:SECONDARY", "CLICK:SECONDARY"
            ), events);

            root.close();
        }
    }


    @Test
    void throwingInvalidPressCancellationPreservesReentrantReplacementPress() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 160, 60))
            .setHitTestEnabled(false);
        UiElement invalidated = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement replacement = new UiElement().setBounds(new Bounds2(60, 0, 100, 40));
        root.addChild(invalidated).addChild(replacement);

        try (UiPointerRouter router = new UiPointerRouter()) {
            List<String> events = new ArrayList<>();
            invalidated.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
                events.add("CANCEL:PRIMARY");
                // Establish a valid independent press before this cancellation
                // callback fails. Reconciliation must preserve that new press.
                assertEquals(java.util.Optional.of(replacement), router.press(root,
                    PointerEventData.button(1003, 70, 10, PointerButton.SECONDARY)));
                throw new IllegalStateException("primary cancellation failure");
            });
            replacement.addEventListener(UiEventType.POINTER_DOWN, false,
                event -> events.add("DOWN:SECONDARY"));
            replacement.addEventListener(UiEventType.POINTER_UP, false,
                event -> events.add("UP:SECONDARY"));
            replacement.addEventListener(UiEventType.CLICK, false,
                event -> events.add("CLICK:SECONDARY"));

            assertEquals(java.util.Optional.of(invalidated), router.press(root,
                PointerEventData.button(1003, 10, 10, PointerButton.PRIMARY)));
            root.removeChild(invalidated);

            assertThrows(IllegalStateException.class, () -> router.move(root,
                PointerEventData.position(1003, 70, 10)));
            assertEquals(List.of("CANCEL:PRIMARY", "DOWN:SECONDARY"), events);

            assertEquals(java.util.Optional.of(replacement), router.release(root,
                PointerEventData.button(1003, 70, 10, PointerButton.SECONDARY)));
            assertEquals(List.of(
                "CANCEL:PRIMARY", "DOWN:SECONDARY",
                "UP:SECONDARY", "CLICK:SECONDARY"
            ), events);

            root.close();
        }
    }


    @Test
    void throwingInvalidCaptureCancellationPreservesOtherButtonPress() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 200, 60))
            .setHitTestEnabled(false);
        UiElement invalidated = new UiElement().setBounds(new Bounds2(0, 0, 40, 40));
        UiElement replacement = new UiElement().setBounds(new Bounds2(60, 0, 100, 40));
        UiElement captureTarget = new UiElement().setBounds(new Bounds2(120, 0, 160, 40));
        root.addChild(invalidated).addChild(replacement).addChild(captureTarget);

        try (UiPointerRouter router = new UiPointerRouter()) {
            List<String> events = new ArrayList<>();
            invalidated.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
                events.add("CANCEL:PRIMARY");
                assertTrue(router.capturePointer(1004, captureTarget));
                root.removeChild(captureTarget);
            });
            captureTarget.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
                events.add("CANCEL:CAPTURE");
                throw new IllegalStateException("capture cancellation failure");
            });
            replacement.addEventListener(UiEventType.POINTER_UP, false,
                event -> events.add("UP:SECONDARY"));
            replacement.addEventListener(UiEventType.CLICK, false,
                event -> events.add("CLICK:SECONDARY"));

            assertEquals(java.util.Optional.of(replacement), router.press(root,
                PointerEventData.button(1004, 70, 10, PointerButton.SECONDARY)));
            assertEquals(java.util.Optional.of(invalidated), router.press(root,
                PointerEventData.button(1004, 10, 10, PointerButton.PRIMARY)));
            root.removeChild(invalidated);

            assertThrows(IllegalStateException.class, () -> router.move(root,
                PointerEventData.position(1004, 70, 10)));
            assertEquals(List.of("CANCEL:PRIMARY", "CANCEL:CAPTURE"), events);

            assertEquals(java.util.Optional.of(replacement), router.release(root,
                PointerEventData.button(1004, 70, 10, PointerButton.SECONDARY)));
            assertEquals(List.of(
                "CANCEL:PRIMARY", "CANCEL:CAPTURE",
                "UP:SECONDARY", "CLICK:SECONDARY"
            ), events);

            root.close();
        }
    }

}
