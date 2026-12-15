package dev.chunkover.lanthanum.api.render;

import dev.chunkover.lanthanum.core.ui.render.UiRenderCommand;

import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Shared registry for custom UI command renderers.
 *
 * <p>The API and registration names are identical on Fabric and NeoForge.
 * A platform adapter dispatches unknown commands through this registry.</p>
 */
public final class UiRenderers {
    private static final CopyOnWriteArrayList<Entry<?>> RENDERERS = new CopyOnWriteArrayList<>();

    private UiRenderers() {
    }

    /**
     * Registers a renderer for a concrete command class.
     * The first compatible registration in registration order handles a command.
     */
    public static synchronized <C extends UiRenderCommand> Registration register(
            Class<C> commandType, UiCommandRenderer<C> renderer) {
        Objects.requireNonNull(commandType, "commandType");
        Objects.requireNonNull(renderer, "renderer");
        if (commandType.isInterface() || java.lang.reflect.Modifier.isAbstract(commandType.getModifiers())) {
            throw new IllegalArgumentException("A concrete command class is required");
        }
        for (Entry<?> entry : RENDERERS) {
            if (entry.commandType == commandType) {
                throw new IllegalStateException("A renderer is already registered for " + commandType.getName());
            }
        }
        Entry<C> entry = new Entry<>(commandType, renderer);
        RENDERERS.add(entry);
        return () -> RENDERERS.remove(entry);
    }

    /** Dispatches a custom command; returns false when no renderer accepts it. */
    public static boolean dispatch(UiRenderCommand command, UiRenderContext context) {
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(context, "context");
        for (Entry<?> entry : RENDERERS) {
            if (entry.commandType.isInstance(command)) {
                entry.render(command, context);
                return true;
            }
        }
        return false;
    }

    /** Clears registrations during controlled client teardown. */
    public static synchronized void clear() {
        RENDERERS.clear();
    }

    @FunctionalInterface
    public interface Registration extends AutoCloseable {
        @Override
        void close();
    }

    private static final class Entry<C extends UiRenderCommand> {
        private final Class<C> commandType;
        private final UiCommandRenderer<C> renderer;

        private Entry(Class<C> commandType, UiCommandRenderer<C> renderer) {
            this.commandType = commandType;
            this.renderer = renderer;
        }

        private void render(UiRenderCommand command, UiRenderContext context) {
            renderer.render(commandType.cast(command), context);
        }
    }
}
