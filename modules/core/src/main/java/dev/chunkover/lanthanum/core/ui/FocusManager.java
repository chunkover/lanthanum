package dev.chunkover.lanthanum.core.ui;

import dev.chunkover.lanthanum.core.ui.event.UiEvent;
import dev.chunkover.lanthanum.core.ui.event.UiEventDispatcher;
import dev.chunkover.lanthanum.core.ui.event.UiEventType;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Deterministic keyboard-focus owner for one retained UI subtree.
 *
 * Traversal is depth-first in child insertion order and wraps at either end.
 * The manager does not own or dispose the root element.
 */
public final class FocusManager implements AutoCloseable {
    private final UiElement root;
    private final UiEventDispatcher dispatcher;
    private UiElement focused;
    private long focusGeneration;
    private boolean closed;

    public FocusManager(UiElement root) {
        this(root, new UiEventDispatcher());
    }

    public FocusManager(UiElement root, UiEventDispatcher dispatcher) {
        this.root = Objects.requireNonNull(root, "root");
        this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
        if (root.isDisposed()) {
            throw new IllegalArgumentException("Focus root has been disposed");
        }
    }

    UiElement root() {
        return root;
    }

    public Optional<UiElement> focused() {
        ensureOpen();
        if (focused != null && (!isEligible(focused) || !isWithinRoot(focused))) clearFocus();
        return Optional.ofNullable(focused);
    }

    /** Returns true only when the current focus owner explicitly accepts text input. */
    public boolean focusedAcceptsTextInput() {
        return focused().filter(UiElement::acceptsTextInput).isPresent();
    }

    public boolean requestFocus(UiElement element) {
        ensureOpen();
        Objects.requireNonNull(element, "element");
        if (!isWithinRoot(element) || !isEligible(element)) return false;
        if (focused == element) return true;

        UiElement previous = focused;
        // Expose the transitional no-focus state while notifying the previous
        // owner. A reentrant request can then become the sole next owner without
        // receiving a spurious FOCUS_LOST for an element that never gained focus.
        focused = null;
        long transition = ++focusGeneration;
        dispatchFocusEvent(previous, UiEventType.FOCUS_LOST);
        if (focusGeneration != transition || focused != null) return true;
        // Event handlers may mutate or dispose the requested target while the
        // previous owner is being notified. Never install a stale focus owner.
        if (!isEligible(element) || !isWithinRoot(element)) return false;

        focused = element;
        ++focusGeneration;
        dispatchFocusEvent(element, UiEventType.FOCUS_GAINED);
        // FOCUS_GAINED handlers are allowed to mutate the retained tree or
        // change eligibility synchronously. Do not leave a stale owner behind.
        if (focused == element && (!isEligible(element) || !isWithinRoot(element))) {
            clearFocus();
        }
        return focused == element;
    }

    public boolean clearFocus() {
        ensureOpen();
        if (focused == null) return false;
        UiElement previous = focused;
        focused = null;
        ++focusGeneration;
        dispatchFocusEvent(previous, UiEventType.FOCUS_LOST);
        return true;
    }

    /** Moves focus in depth-first order, wrapping at either end. */
    public boolean moveFocus(boolean forward) {
        ensureOpen();
        List<UiElement> candidates = new ArrayList<>();
        collectFocusable(root, candidates);
        if (candidates.isEmpty()) {
            clearFocus();
            return false;
        }

        int currentIndex = candidates.indexOf(focused);
        int nextIndex;
        if (currentIndex < 0) {
            nextIndex = forward ? 0 : candidates.size() - 1;
        } else {
            int delta = forward ? 1 : -1;
            nextIndex = Math.floorMod(currentIndex + delta, candidates.size());
        }
        return requestFocus(candidates.get(nextIndex));
    }

    public boolean dispatchToFocused(UiEvent event) {
        ensureOpen();
        Objects.requireNonNull(event, "event");
        UiElement target = focused().orElse(null);
        if (target == null) return false;
        dispatcher.dispatch(target, event);
        return true;
    }

    @Override
    public void close() {
        if (closed) return;
        UiElement previous = focused;
        focused = null;
        ++focusGeneration;
        // Mark closed before notifying listeners so reentrant calls cannot
        // resurrect focus while teardown is in progress.
        closed = true;
        if (previous != null && !previous.isDisposed()) {
            dispatcher.dispatch(previous, new UiEvent(UiEventType.FOCUS_LOST));
        }
    }

    private void collectFocusable(UiElement element, List<UiElement> output) {
        if (!element.isVisible() || !element.isEnabled()) return;
        if (element.isFocusable() && element.isEffectivelyVisibleAndEnabled()) {
            output.add(element);
        }
        for (UiElement child : element.children()) {
            collectFocusable(child, output);
        }
    }

    private boolean isEligible(UiElement element) {
        return !element.isDisposed()
            && element.isFocusable()
            && element.isEffectivelyVisibleAndEnabled();
    }

    private boolean isWithinRoot(UiElement element) {
        UiElement current = element;
        while (current != null) {
            if (current == root) return true;
            current = current.parent();
        }
        return false;
    }

    private void dispatchFocusEvent(UiElement element, UiEventType type) {
        if (element != null && !element.isDisposed()) {
            dispatcher.dispatch(element, new UiEvent(type));
        }
    }

    private void ensureOpen() {
        if (closed) throw new IllegalStateException("FocusManager has been closed");
        if (root.isDisposed()) throw new IllegalStateException("Focus root has been disposed");
    }
}
