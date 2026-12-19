package dev.chunkover.lanthanum.core.ui;

import dev.chunkover.lanthanum.core.runtime.SpatialInstance;
import dev.chunkover.lanthanum.core.runtime.SpatialRuntime;
import dev.chunkover.lanthanum.core.scene.SpatialNode;
import dev.chunkover.lanthanum.core.ui.event.KeyCode;
import dev.chunkover.lanthanum.core.ui.event.KeyEventData;
import dev.chunkover.lanthanum.core.ui.event.KeyModifier;
import dev.chunkover.lanthanum.core.ui.event.TextInputEventData;
import dev.chunkover.lanthanum.core.ui.event.UiEvent;
import dev.chunkover.lanthanum.core.ui.event.UiEventType;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Owns one keyboard focus across every UI root registered in a spatial runtime.
 *
 * <p>Pointer routing remains surface-specific; keyboard focus is runtime-wide.
 * The manager discovers UI roots from interactive scene nodes and keeps their
 * traversal order deterministic (runtime instance order, then scene-tree order).
 * It does not own or dispose UI roots.</p>
 */
public final class SpatialRuntimeFocusManager implements AutoCloseable {
    private final SpatialRuntime runtime;
    private final Map<UiElement, FocusManager> managers = new IdentityHashMap<>();
    private final List<UiElement> orderedRoots = new ArrayList<>();
    private UiElement focusedRoot;
    private boolean closed;

    public SpatialRuntimeFocusManager(SpatialRuntime runtime) {
        this.runtime = Objects.requireNonNull(runtime, "runtime");
    }

    /** Refreshes registered roots after scene or UI-tree mutations. */
    public void synchronize() {
        ensureOpen();
        if (runtime.isClosed()) {
            for (FocusManager manager : managers.values()) manager.close();
            managers.clear();
            orderedRoots.clear();
            focusedRoot = null;
            return;
        }
        List<UiElement> discovered = new ArrayList<>();
        for (SpatialInstance instance : runtime.instances()) {
            if (instance.isDisposed() || !instance.isAvailable()) continue;
            collect(instance.scene().root(), discovered);
        }

        for (UiElement root : List.copyOf(managers.keySet())) {
            if (!discovered.contains(root) || root.isDisposed()) {
                FocusManager removed = managers.remove(root);
                if (focusedRoot == root) {
                    if (!root.isDisposed()) removed.clearFocus();
                    focusedRoot = null;
                }
                removed.close();
            }
        }
        for (UiElement root : discovered) {
            if (!root.isDisposed()) managers.computeIfAbsent(root, FocusManager::new);
        }
        orderedRoots.clear();
        for (UiElement root : discovered) {
            if (managers.containsKey(root) && !orderedRoots.contains(root)) orderedRoots.add(root);
        }
        if (focusedRoot != null && !managers.containsKey(focusedRoot)) focusedRoot = null;
        if (focusedRoot != null) managers.get(focusedRoot).focused();
    }

    public Optional<UiElement> focused() {
        ensureOpen();
        synchronize();
        if (focusedRoot == null) return Optional.empty();
        Optional<UiElement> current = managers.get(focusedRoot).focused();
        if (current.isEmpty()) focusedRoot = null;
        return current;
    }

    /** Returns true only when the runtime's focus owner explicitly accepts text input. */
    public boolean focusedAcceptsTextInput() {
        ensureOpen();
        synchronize();
        return focusedRoot != null && managers.get(focusedRoot).focusedAcceptsTextInput();
    }

    /** Requests focus for an element belonging to a currently registered UI root. */
    public boolean requestFocus(UiElement element) {
        ensureOpen();
        Objects.requireNonNull(element, "element");
        synchronize();
        for (UiElement root : orderedRoots) {
            if (isWithinRoot(element, root)) {
                if (focusedRoot != null && focusedRoot != root) managers.get(focusedRoot).clearFocus();
                if (managers.get(root).requestFocus(element)) {
                    focusedRoot = root;
                    return true;
                }
                return false;
            }
        }
        return false;
    }

    public boolean clearFocus() {
        ensureOpen();
        synchronize();
        if (focusedRoot == null) return false;
        FocusManager manager = managers.get(focusedRoot);
        focusedRoot = null;
        return manager != null && manager.clearFocus();
    }

    /** Traverses all registered UI roots, wrapping globally. */
    public boolean moveFocus(boolean forward) {
        ensureOpen();
        synchronize();
        List<UiElement> candidates = new ArrayList<>();
        for (UiElement root : orderedRoots) collectFocusable(root, candidates);
        if (candidates.isEmpty()) {
            clearFocus();
            return false;
        }
        UiElement current = focused().orElse(null);
        int index = candidates.indexOf(current);
        int next = index < 0
            ? (forward ? 0 : candidates.size() - 1)
            : Math.floorMod(index + (forward ? 1 : -1), candidates.size());
        return requestFocus(candidates.get(next));
    }

    public boolean dispatchKeyDown(KeyEventData keyEvent) {
        Objects.requireNonNull(keyEvent, "keyEvent");
        if (keyEvent.key().equals(KeyCode.TAB)
            && keyEvent.modifiers().stream().noneMatch(modifier ->
                modifier == KeyModifier.CONTROL
                    || modifier == KeyModifier.ALT
                    || modifier == KeyModifier.META)) {
            return moveFocus(!keyEvent.modifiers().contains(KeyModifier.SHIFT));
        }
        return dispatch(UiEventType.KEY_DOWN, keyEvent);
    }

    public boolean dispatchKeyUp(KeyEventData keyEvent) {
        return dispatch(UiEventType.KEY_UP, Objects.requireNonNull(keyEvent, "keyEvent"));
    }

    /** Delivers IME composition, commit, or cancellation without synthesizing key events. */
    public boolean dispatchTextInput(TextInputEventData textInputEvent) {
        return dispatch(UiEventType.TEXT_INPUT, Objects.requireNonNull(textInputEvent, "textInputEvent"));
    }

    private boolean dispatch(UiEventType type, Object payload) {
        ensureOpen();
        synchronize();
        UiElement target = focused().orElse(null);
        if (target == null) return false;
        return managers.get(focusedRoot).dispatchToFocused(new UiEvent(type, payload));
    }

    private static void collect(SpatialNode node, List<UiElement> roots) {
        if (!node.isVisible()) return;
        if (node.isInteractive() && node.surfaceGeometry().isPresent()
            && node.uiRoot().filter(root -> !root.isDisposed()).isPresent()) {
            roots.add(node.uiRoot().orElseThrow());
        }
        for (SpatialNode child : node.children()) collect(child, roots);
    }

    private static void collectFocusable(UiElement element, List<UiElement> output) {
        if (!element.isVisible() || !element.isEnabled()) return;
        if (element.isFocusable() && element.isEffectivelyVisibleAndEnabled()) output.add(element);
        for (UiElement child : element.children()) collectFocusable(child, output);
    }

    private static boolean isWithinRoot(UiElement element, UiElement root) {
        UiElement current = element;
        while (current != null) {
            if (current == root) return true;
            current = current.parent();
        }
        return false;
    }

    @Override
    public void close() {
        if (closed) return;
        for (FocusManager manager : managers.values()) manager.close();
        managers.clear();
        orderedRoots.clear();
        focusedRoot = null;
        closed = true;
    }

    private void ensureOpen() {
        if (closed) throw new IllegalStateException("SpatialRuntimeFocusManager has been closed");
    }

}
