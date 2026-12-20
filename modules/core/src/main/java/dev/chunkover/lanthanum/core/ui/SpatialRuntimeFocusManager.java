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
import dev.chunkover.lanthanum.core.ui.event.UiEventDispatcher;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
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
    private final Map<KeyIdentity, PressedKey> pressedKeys = new LinkedHashMap<>();
    private final UiEventDispatcher keyDispatcher = new UiEventDispatcher();
    private UiElement focusedRoot;
    private UiElement compositionOwner;
    private UiElement compositionRoot;
    private long focusMutationVersion;
    private boolean tabTraversalPressed;
    private int focusTransitionDepth;
    private boolean closed;

    private record PressedKey(UiElement owner, KeyEventData data) { }

    private record KeyIdentity(KeyCode key, KeyEventData.KeyLocation location) {
        private static KeyIdentity of(KeyEventData event) {
            return new KeyIdentity(event.key(), event.location());
        }
    }

    public SpatialRuntimeFocusManager(SpatialRuntime runtime) {
        this.runtime = Objects.requireNonNull(runtime, "runtime");
    }

    /** Refreshes registered roots after scene or UI-tree mutations. */
    public void synchronize() {
        ensureOpen();
        if (runtime.isClosed()) {
            List<FocusManager> removed = new ArrayList<>(managers.values());
            managers.clear();
            orderedRoots.clear();
            focusedRoot = null;
            tabTraversalPressed = false;
            // Publish the empty registry before callbacks so reentrant requests
            // cannot target roots belonging to a closed runtime.
            Throwable failure = null;
            try {
                cancelPressedKeys();
            } catch (RuntimeException | Error exception) {
                failure = appendFailure(failure, exception);
            }
            try {
                cancelComposition();
            } catch (RuntimeException | Error exception) {
                failure = appendFailure(failure, exception);
            }
            failure = closeManagers(removed, failure);
            rethrowFailure(failure);
            return;
        }

        List<UiElement> discovered = new ArrayList<>();
        for (SpatialInstance instance : runtime.instances()) {
            if (instance.isDisposed() || !instance.isAvailable()) continue;
            collect(instance.scene().root(), discovered);
        }

        // Stage the complete registry transition before dispatching any user
        // callbacks. FOCUS_LOST / composition-cancel listeners may reenter this
        // manager and must observe only the new scene topology.
        List<FocusManager> removed = new ArrayList<>();
        for (UiElement root : List.copyOf(managers.keySet())) {
            if (!discovered.contains(root) || root.isDisposed()) {
                FocusManager manager = managers.remove(root);
                if (manager != null) removed.add(manager);
                if (focusedRoot == root) focusedRoot = null;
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

        Throwable failure = null;
        if (!removed.isEmpty() && pressedKeys.values().stream().anyMatch(pressed ->
            removed.stream().anyMatch(manager -> isWithinRoot(pressed.owner(), manager.root())))) {
            try {
                cancelPressedKeys();
            } catch (RuntimeException | Error exception) {
                failure = appendFailure(failure, exception);
            }
        }

        boolean compositionInvalid = compositionOwner != null
            && (compositionOwner.isDisposed()
                || !compositionOwner.isFocusable()
                || !compositionOwner.isEffectivelyVisibleAndEnabled()
                || !compositionOwner.acceptsTextInput()
                || compositionRoot == null
                || !managers.containsKey(compositionRoot)
                || !isWithinRoot(compositionOwner, compositionRoot)
                || removedRootOwns(compositionOwner, removed));
        if (compositionInvalid) {
            try {
                cancelComposition();
            } catch (RuntimeException | Error exception) {
                failure = appendFailure(failure, exception);
            }
        }
        // Removed managers are already unreachable from the public registry.
        // Attempt every final focus-loss notification even if one listener fails.
        failure = closeManagers(removed, failure);
        rethrowFailure(failure);
    }

    private boolean removedRootOwns(UiElement element, List<FocusManager> removed) {
        for (FocusManager manager : removed) {
            if (isWithinRoot(element, manager.root())) return true;
        }
        return false;
    }

    public Optional<UiElement> focused() {
        ensureOpen();
        synchronize();
        if (focusedRoot == null) {
            cancelPressedKeys();
            return Optional.empty();
        }
        UiElement root = focusedRoot;
        FocusManager manager = managers.get(root);
        if (manager == null) {
            if (focusedRoot == root) focusedRoot = null;
            return Optional.empty();
        }
        boolean invalidPressedOwner = pressedKeys.values().stream().anyMatch(pressed -> {
            UiElement owner = pressed.owner();
            return owner.isDisposed() || !owner.isFocusable()
                || !owner.isEffectivelyVisibleAndEnabled() || !isWithinRoot(owner, root);
        });
        if (invalidPressedOwner) cancelPressedKeys();

        long mutationVersion = focusMutationVersion;
        Optional<UiElement> current = manager.focused();
        // FocusManager may dispatch FOCUS_LOST while lazily clearing a
        // detached/disabled target. A listener can reentrantly request focus
        // in another root; do not overwrite that newer runtime-wide owner.
        if (focusMutationVersion != mutationVersion) return focused();
        if (current.isEmpty() && focusedRoot == root && managers.get(root) == manager) {
            focusedRoot = null;
        }
        cancelPressedKeysExcept(current.orElse(null));
        return current;
    }

    /** Returns true only when the runtime's focus owner explicitly accepts text input. */
    public boolean focusedAcceptsTextInput() {
        ensureOpen();
        synchronize();
        UiElement root = focusedRoot;
        FocusManager manager = root == null ? null : managers.get(root);
        if (manager == null) return false;
        boolean accepts = manager.focusedAcceptsTextInput();
        return !closed && focusedRoot == root && managers.get(root) == manager && accepts;
    }

    /** Requests focus for an element belonging to a currently registered UI root. */
    public boolean requestFocus(UiElement element) {
        ensureOpen();
        Objects.requireNonNull(element, "element");
        synchronize();
        focusTransitionDepth++;
        try {
            return requestFocusDuringTransition(element);
        } finally {
            focusTransitionDepth--;
        }
    }

    private boolean requestFocusDuringTransition(UiElement element) {
        long requestVersion = ++focusMutationVersion;
        for (UiElement root : orderedRoots) {
            if (isWithinRoot(element, root)) {
                if (compositionOwner != null && compositionOwner != element
                    && element.isFocusable() && element.isEffectivelyVisibleAndEnabled()) {
                    cancelComposition();
                    if (focusMutationVersion != requestVersion) {
                        return focused().filter(current -> current == element).isPresent();
                    }
                }
                if (focusedRoot != null && focusedRoot != root) {
                    cancelComposition();
                    if (focusMutationVersion != requestVersion) {
                        return focused().filter(current -> current == element).isPresent();
                    }
                    UiElement previousRoot = focusedRoot;
                    FocusManager previousManager = managers.get(previousRoot);
                    cancelPressedKeys();
                    if (focusMutationVersion != requestVersion) {
                        return focused().filter(current -> current == element).isPresent();
                    }
                    if (previousManager != null) previousManager.clearFocus();
                    if (focusMutationVersion != requestVersion) {
                        return focused().filter(current -> current == element).isPresent();
                    }
                }
                FocusManager nextManager = managers.get(root);
                UiElement currentOwner = nextManager == null ? null : nextManager.focused().orElse(null);
                if (currentOwner != element) cancelPressedKeys();
                if (focusMutationVersion != requestVersion) {
                    return focused().filter(current -> current == element).isPresent();
                }
                focusedRoot = root;
                boolean accepted = nextManager.requestFocus(element);
                if (focusMutationVersion != requestVersion) {
                    return focused().filter(current -> current == element).isPresent();
                }
                if (!accepted) {
                    if (focusedRoot == root && managers.get(root).focused().isEmpty()) focusedRoot = null;
                    return false;
                }
                return true;
            }
        }
        return false;
    }

    public boolean clearFocus() {
        ensureOpen();
        synchronize();
        focusTransitionDepth++;
        try {
            long requestVersion = ++focusMutationVersion;
            tabTraversalPressed = false;
            if (focusedRoot == null) return false;
            FocusManager manager = managers.get(focusedRoot);
            cancelPressedKeys();
            cancelComposition();
            if (focusMutationVersion != requestVersion) return true;
            focusedRoot = null;
            return manager != null && manager.clearFocus();
        } finally {
            focusTransitionDepth--;
        }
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
        ensureOpen();
        if (focusTransitionDepth > 0) return false;
        if (keyEvent.key().equals(KeyCode.TAB)
            && keyEvent.modifiers().stream().noneMatch(modifier ->
                modifier == KeyModifier.CONTROL
                    || modifier == KeyModifier.ALT
                    || modifier == KeyModifier.META)) {
            if (keyEvent.repeat()) return tabTraversalPressed;
            tabTraversalPressed = moveFocus(!keyEvent.modifiers().contains(KeyModifier.SHIFT));
            return tabTraversalPressed;
        }

        synchronize();
        KeyIdentity identity = KeyIdentity.of(keyEvent);
        PressedKey existing = pressedKeys.get(identity);
        if (existing != null) {
            if (keyEvent.repeat() && !existing.owner().isDisposed()) {
                keyDispatcher.dispatch(existing.owner(), new UiEvent(UiEventType.KEY_DOWN, keyEvent));
                return true;
            }
            return false;
        }

        // A repeat is only valid for a key whose initial press was observed
        // by this focus manager. In particular, never adopt a key that was
        // already held when window focus returned.
        if (keyEvent.repeat()) return false;
        UiElement target = focused().orElse(null);
        if (target == null) return false;
        pressedKeys.put(identity, new PressedKey(target, keyEvent));
        keyDispatcher.dispatch(target, new UiEvent(UiEventType.KEY_DOWN, keyEvent));
        return true;
    }

    public boolean dispatchKeyUp(KeyEventData keyEvent) {
        Objects.requireNonNull(keyEvent, "keyEvent");
        ensureOpen();
        if (focusTransitionDepth > 0) return false;
        if (keyEvent.key().equals(KeyCode.TAB) && tabTraversalPressed) {
            tabTraversalPressed = false;
            return true;
        }

        synchronize();
        PressedKey pressed = pressedKeys.remove(KeyIdentity.of(keyEvent));
        if (pressed == null || pressed.owner().isDisposed()) return false;
        keyDispatcher.dispatch(pressed.owner(), new UiEvent(UiEventType.KEY_UP, keyEvent));
        return true;
    }

    private void cancelPressedKeys() {
        if (pressedKeys.isEmpty()) return;
        List<PressedKey> pending = new ArrayList<>(pressedKeys.values());
        pressedKeys.clear();
        Throwable failure = null;
        for (PressedKey pressed : pending) {
            UiElement owner = pressed.owner();
            if (owner.isDisposed()) continue;
            try {
                keyDispatcher.dispatch(owner, new UiEvent(UiEventType.KEY_CANCEL, pressed.data()));
            } catch (RuntimeException | Error exception) {
                failure = appendFailure(failure, exception);
            }
        }
        rethrowFailure(failure);
    }

    private static Throwable closeManagers(List<FocusManager> managers, Throwable failure) {
        for (FocusManager manager : managers) {
            try {
                manager.close();
            } catch (RuntimeException | Error exception) {
                failure = appendFailure(failure, exception);
            }
        }
        return failure;
    }

    private static Throwable appendFailure(Throwable previous, Throwable next) {
        if (previous == null) return next;
        if (previous != next) previous.addSuppressed(next);
        return previous;
    }

    private static void rethrowFailure(Throwable failure) {
        if (failure instanceof RuntimeException runtimeException) throw runtimeException;
        if (failure instanceof Error error) throw error;
    }

    private void cancelPressedKeysExcept(UiElement currentOwner) {
        if (pressedKeys.isEmpty()) return;
        boolean hasStaleOwner = pressedKeys.values().stream().anyMatch(pressed -> pressed.owner() != currentOwner);
        if (hasStaleOwner) cancelPressedKeys();
    }

    /** Delivers IME composition, commit, or cancellation without synthesizing key events. */
    public boolean dispatchTextInput(TextInputEventData textInputEvent) {
        ensureOpen();
        Objects.requireNonNull(textInputEvent, "textInputEvent");
        synchronize();

        if (textInputEvent.type() == TextInputEventData.Type.CANCEL) {
            return cancelComposition();
        }

        UiElement target = focused().orElse(null);
        if (target == null || !target.acceptsTextInput()) return false;
        UiElement targetRoot = focusedRoot;
        FocusManager targetManager = managers.get(targetRoot);
        if (targetManager == null) return false;
        if (textInputEvent.type() == TextInputEventData.Type.COMPOSITION_UPDATE) {
            if (compositionOwner != null && compositionOwner != target) {
                long mutationVersion = focusMutationVersion;
                cancelComposition();
                // A cancellation listener may synchronously move focus or
                // mutate the scene. Never deliver this update to a stale owner.
                if (focusMutationVersion != mutationVersion
                    || focusedRoot != targetRoot
                    || managers.get(targetRoot) != targetManager
                    || targetManager.focused().orElse(null) != target
                    || !target.acceptsTextInput()) {
                    return false;
                }
            }
            // Establish ownership before dispatch: handlers may synchronously
            // transfer focus, which must cancel this composition before FOCUS_LOST.
            compositionOwner = target;
            compositionRoot = targetRoot;
        } else if (compositionOwner == target) {
            // A committed string terminates the active pre-edit composition.
            compositionOwner = null;
            compositionRoot = null;
        }

        boolean delivered = targetManager.dispatchToFocused(new UiEvent(UiEventType.TEXT_INPUT, textInputEvent));
        if (textInputEvent.type() == TextInputEventData.Type.COMPOSITION_UPDATE) {
            if (!delivered && compositionOwner == target) {
                compositionOwner = null;
                compositionRoot = null;
            } else if (delivered && compositionOwner == target && !closed) {
                // Event handlers may synchronously disable, hide, detach, or
                // dispose the owner without requesting focus explicitly. Re-run
                // lifecycle validation before returning to the platform adapter.
                synchronize();
            }
        } else if (delivered && textInputEvent.type() == TextInputEventData.Type.COMMIT && !closed) {
            // A commit handler can invalidate its focused element just like a
            // composition handler. Resolve stale focus before accepting another
            // platform text event, while preserving any reentrant focus change.
            focused();
        }
        return delivered;
    }

    /** Cancels the active pre-edit composition before its owner loses focus. */
    private boolean cancelComposition() {
        UiElement owner = compositionOwner;
        compositionOwner = null;
        compositionRoot = null;
        if (owner == null || owner.isDisposed()) return false;
        new UiEventDispatcher().dispatch(
            owner, new UiEvent(UiEventType.TEXT_INPUT, TextInputEventData.cancelComposition())
        );
        return true;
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
        // Make teardown atomic from listeners' point of view. Reentrant public
        // calls fail rather than repopulating a manager that is being closed.
        closed = true;
        List<FocusManager> closingManagers = new ArrayList<>(managers.values());
        managers.clear();
        orderedRoots.clear();
        focusedRoot = null;
        tabTraversalPressed = false;
        Throwable failure = null;
        try {
            cancelPressedKeys();
        } catch (RuntimeException | Error exception) {
            failure = appendFailure(failure, exception);
        }
        try {
            cancelComposition();
        } catch (RuntimeException | Error exception) {
            failure = appendFailure(failure, exception);
        }
        failure = closeManagers(closingManagers, failure);
        rethrowFailure(failure);
    }

    private void ensureOpen() {
        if (closed) throw new IllegalStateException("SpatialRuntimeFocusManager has been closed");
    }

}
