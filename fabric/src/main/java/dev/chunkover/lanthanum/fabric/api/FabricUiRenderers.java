package dev.chunkover.lanthanum.fabric.api;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.chunkover.lanthanum.core.render.SpatialSurfaceSnapshot;
import dev.chunkover.lanthanum.core.render.SpatialUiSnapshot;
import dev.chunkover.lanthanum.core.ui.render.UiRenderCommand;
import net.minecraft.client.renderer.SubmitNodeCollector;

import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Registry for Fabric-specific renderers of custom UI commands.
 *
 * <p>Register once during mod initialization. The registry is safe to modify
 * from initialization threads; dispatch uses a stable copy-on-write view.
 * The first registered renderer whose command type accepts a command wins.</p>
 */
public final class FabricUiRenderers {
    private static final CopyOnWriteArrayList<Entry<?>> RENDERERS = new CopyOnWriteArrayList<>();

    private FabricUiRenderers() {
    }

    /**
     * Registers a renderer for a custom command class.
     *
     * @throws IllegalStateException if a renderer for the exact class is already registered
     */
    public static synchronized <C extends UiRenderCommand> Registration register(
            Class<C> commandType, FabricUiCommandRenderer<C> renderer) {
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

    /** Dispatches a command to the first compatible registered renderer. */
    public static boolean submit(UiRenderCommand command, SpatialSurfaceSnapshot surface,
                                 SpatialUiSnapshot ui, PoseStack poseStack,
                                 SubmitNodeCollector collector) {
        Objects.requireNonNull(command, "command");
        for (Entry<?> entry : RENDERERS) {
            if (entry.commandType.isInstance(command)) {
                entry.submit(command, surface, ui, poseStack, collector);
                return true;
            }
        }
        return false;
    }

    /** Removes all registrations. Intended for controlled client teardown and tests. */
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
        private final FabricUiCommandRenderer<C> renderer;

        private Entry(Class<C> commandType, FabricUiCommandRenderer<C> renderer) {
            this.commandType = commandType;
            this.renderer = renderer;
        }

        private void submit(UiRenderCommand command, SpatialSurfaceSnapshot surface,
                            SpatialUiSnapshot ui, PoseStack poseStack,
                            SubmitNodeCollector collector) {
            renderer.submit(commandType.cast(command), surface, ui, poseStack, collector);
        }
    }
}
