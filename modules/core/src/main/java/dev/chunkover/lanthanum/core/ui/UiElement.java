package dev.chunkover.lanthanum.core.ui;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.ui.event.UiEvent;
import dev.chunkover.lanthanum.core.ui.event.UiEventListener;
import dev.chunkover.lanthanum.core.ui.event.UiEventType;
import dev.chunkover.lanthanum.core.ui.layout.Layout;
import dev.chunkover.lanthanum.core.ui.layout.Size2;
import dev.chunkover.lanthanum.core.ui.render.UiVisual;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Backend-neutral retained UI element. It owns tree and semantic state, but
 * never owns renderer or GPU resources.
 */
public class UiElement implements AutoCloseable {
    private static final AtomicLong NEXT_ID = new AtomicLong(1);

    private final long id = NEXT_ID.getAndIncrement();
    private final List<UiElement> children = new ArrayList<>();
    private final Map<UiEventType, List<ListenerRegistration>> listeners =
        new EnumMap<>(UiEventType.class);
    private UiElement parent;
    private Bounds2 bounds = new Bounds2(0, 0, 1, 1);
    private Size2 preferredSize = new Size2(1, 1);
    private Layout layout;
    private UiVisual visual;
    private boolean visible = true;
    private boolean enabled = true;
    private boolean focusable;
    private boolean acceptsTextInput;
    private boolean hitTestEnabled = true;
    private boolean disposed;

    public long id() { return id; }
    public UiElement parent() { return parent; }

    public List<UiElement> children() {
        ensureAlive();
        return List.copyOf(children);
    }

    public Bounds2 bounds() {
        ensureAlive();
        return bounds;
    }

    public UiElement setBounds(Bounds2 bounds) {
        ensureAlive();
        this.bounds = Objects.requireNonNull(bounds, "bounds");
        return this;
    }

    public Size2 preferredSize() {
        ensureAlive();
        return preferredSize;
    }

    public UiElement setPreferredSize(Size2 preferredSize) {
        ensureAlive();
        this.preferredSize = Objects.requireNonNull(preferredSize, "preferredSize");
        return this;
    }

    public UiElement setLayout(Layout layout) {
        ensureAlive();
        this.layout = layout;
        return this;
    }

    public Layout layout() {
        ensureAlive();
        return layout;
    }

    public UiElement setVisual(UiVisual visual) {
        ensureAlive();
        this.visual = visual;
        return this;
    }

    public UiVisual visual() {
        ensureAlive();
        return visual;
    }

    public UiElement arrangeChildren() {
        ensureAlive();
        if (layout != null) layout.arrange(this);
        return this;
    }

    public void layoutTree() {
        ensureAlive();
        arrangeChildren();
        for (UiElement child : List.copyOf(children)) {
            if (child.isVisible()) child.layoutTree();
        }
    }

    public boolean isVisible() { return !disposed && visible; }

    public UiElement setVisible(boolean visible) {
        ensureAlive();
        this.visible = visible;
        return this;
    }

    public boolean isEnabled() { return !disposed && enabled; }

    public UiElement setEnabled(boolean enabled) {
        ensureAlive();
        this.enabled = enabled;
        return this;
    }

    public boolean isFocusable() { return !disposed && focusable && enabled && visible; }

    public UiElement setFocusable(boolean focusable) {
        ensureAlive();
        this.focusable = focusable;
        return this;
    }

    /** Returns whether this element accepts committed text and IME composition. */
    public boolean acceptsTextInput() { return !disposed && acceptsTextInput; }

    /** Declares whether this element accepts committed text and IME composition. */
    public UiElement setAcceptsTextInput(boolean acceptsTextInput) {
        ensureAlive();
        this.acceptsTextInput = acceptsTextInput;
        return this;
    }

    public boolean isHitTestEnabled() { return !disposed && hitTestEnabled; }

    public UiElement setHitTestEnabled(boolean hitTestEnabled) {
        ensureAlive();
        this.hitTestEnabled = hitTestEnabled;
        return this;
    }

    public boolean isDisposed() { return disposed; }

    public UiElement addChild(UiElement child) {
        ensureAlive();
        Objects.requireNonNull(child, "child").ensureAlive();
        if (child == this || isAncestorOf(child, this)) {
            throw new IllegalArgumentException("Adding this child would create a UI tree cycle");
        }
        if (child.parent == this) return this;
        if (child.parent != null) child.parent.removeChild(child);
        children.add(child);
        child.parent = this;
        return this;
    }

    public boolean removeChild(UiElement child) {
        ensureAlive();
        if (children.remove(child)) {
            child.parent = null;
            return true;
        }
        return false;
    }

    public AutoCloseable addEventListener(
        UiEventType type,
        boolean capture,
        UiEventListener listener
    ) {
        ensureAlive();
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(listener, "listener");
        ListenerRegistration registration = new ListenerRegistration(capture, listener);
        List<ListenerRegistration> registrations =
            listeners.computeIfAbsent(type, ignored -> new ArrayList<>());
        registrations.add(registration);
        return () -> registrations.remove(registration);
    }

    public boolean isEffectivelyVisibleAndEnabled() {
        UiElement current = this;
        while (current != null) {
            if (!current.visible || !current.enabled || current.disposed) return false;
            current = current.parent;
        }
        return true;
    }

    @Override
    public void close() {
        if (disposed) return;
        if (parent != null) parent.removeChild(this);
        for (UiElement child : List.copyOf(children)) child.close();
        children.clear();
        listeners.clear();
        disposed = true;
    }

    /** Internal dispatch hook used by UiEventDispatcher. */
    public void invokeListeners(UiEvent event, boolean capture) {
        if (disposed) return;
        List<ListenerRegistration> registrations = listeners.get(event.type());
        if (registrations == null) return;
        for (ListenerRegistration registration : List.copyOf(registrations)) {
            if (disposed) return;
            if (registration.capture == capture) registration.listener.handle(event);
            if (disposed || event.isImmediatePropagationStopped()) return;
        }
    }

    /** Internal lifecycle check used by UiEventDispatcher. */
    public void ensureAliveForDispatch() {
        ensureAlive();
    }

    private static boolean isAncestorOf(UiElement possibleAncestor, UiElement node) {
        UiElement current = node.parent;
        while (current != null) {
            if (current == possibleAncestor) return true;
            current = current.parent;
        }
        return false;
    }

    private void ensureAlive() {
        if (disposed) throw new IllegalStateException("UiElement " + id + " has been disposed");
    }

    private record ListenerRegistration(boolean capture, UiEventListener listener) {}
}
