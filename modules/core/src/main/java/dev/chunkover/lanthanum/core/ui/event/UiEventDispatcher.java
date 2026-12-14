package dev.chunkover.lanthanum.core.ui.event;

import dev.chunkover.lanthanum.core.ui.UiElement;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** DOM-style capture/target/bubble event propagation for a retained UI tree. */
public final class UiEventDispatcher {
    public void dispatch(UiElement target, UiEvent event) {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(event, "event");
        target.ensureAliveForDispatch();

        List<UiElement> ancestors = new ArrayList<>();
        UiElement parent = target.parent().orElse(null);
        while (parent != null) {
            parent.ensureAliveForDispatch();
            ancestors.add(parent);
            parent = parent.parent().orElse(null);
        }
        Collections.reverse(ancestors);

        event.beginDispatch(target);
        try {
            for (UiElement ancestor : ancestors) {
                invoke(ancestor, event, UiEventPhase.CAPTURE, true);
                if (event.isPropagationStopped()) return;
            }

            invoke(target, event, UiEventPhase.TARGET, true);
            if (!event.isImmediatePropagationStopped()) {
                invoke(target, event, UiEventPhase.TARGET, false);
            }
            if (event.isPropagationStopped()) return;

            for (int i = ancestors.size() - 1; i >= 0; i--) {
                invoke(ancestors.get(i), event, UiEventPhase.BUBBLE, false);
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
        event.setCurrentTarget(element, phase);
        element.invokeListeners(event, capture);
    }
}
