package dev.chunkover.lanthanum.core.ui.event;

import dev.chunkover.lanthanum.core.ui.UiElement;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * DOM-style capture/target/bubble event propagation for a retained UI tree.
 *
 * <p>The propagation path is snapshotted before dispatch. Reparenting during a
 * listener therefore does not redirect the event to a different set of
 * ancestors. Elements disposed before their turn are skipped, and disposing
 * the target terminates the remaining target and bubble phases.</p>
 */
public final class UiEventDispatcher {
    public void dispatch(UiElement target, UiEvent event) {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(event, "event");
        target.ensureAliveForDispatch();

        List<UiElement> ancestors = new ArrayList<>();
        UiElement parent = target.parent();
        while (parent != null) {
            parent.ensureAliveForDispatch();
            ancestors.add(parent);
            parent = parent.parent();
        }
        Collections.reverse(ancestors);

        event.beginDispatch(target);
        try {
            for (UiElement ancestor : ancestors) {
                if (ancestor.isDisposed()) continue;
                invoke(ancestor, event, UiEventPhase.CAPTURE, true);
                if (event.isPropagationStopped()) return;
                if (target.isDisposed()) return;
            }

            if (target.isDisposed()) return;
            invoke(target, event, UiEventPhase.TARGET, true);
            if (target.isDisposed()) return;
            if (!event.isImmediatePropagationStopped()) {
                invoke(target, event, UiEventPhase.TARGET, false);
            }
            if (event.isPropagationStopped() || target.isDisposed()) return;

            for (int i = ancestors.size() - 1; i >= 0; i--) {
                UiElement ancestor = ancestors.get(i);
                if (ancestor.isDisposed()) continue;
                invoke(ancestor, event, UiEventPhase.BUBBLE, false);
                if (event.isPropagationStopped()) return;
            }
        } finally {
            event.endDispatch();
        }
    }

    private static void invoke(
        UiElement element,
        UiEvent event,
        UiEventPhase phase,
        boolean capture
    ) {
        if (element.isDisposed()) return;
        event.setCurrentTarget(element, phase);
        element.invokeListeners(event, capture);
    }
}
