package dev.chunkover.lanthanum.api.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.chunkover.lanthanum.core.render.SpatialSurfaceSnapshot;
import dev.chunkover.lanthanum.core.render.SpatialUiSnapshot;
import dev.chunkover.lanthanum.core.ui.render.UiRenderCommand;
import net.minecraft.client.renderer.SubmitNodeCollector;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Registry for loader-local renderers of developer-defined UI commands.
 *
 * <p>Register during client initialization. Dispatch chooses the most specific
 * assignable command type; equal-specificity matches preserve registration
 * order. A higher priority wins before type specificity is considered.</p>
 */
public final class UiRenderers {
    private static final CopyOnWriteArrayList<Entry<?>> RENDERERS = new CopyOnWriteArrayList<>();

    private UiRenderers() {
    }

    public static synchronized <C extends UiRenderCommand> Registration register(
            Class<C> commandType, UiCommandRenderer<C> renderer) {
        return register(commandType, 0, renderer);
    }

    public static synchronized <C extends UiRenderCommand> Registration register(
            Class<C> commandType, int priority, UiCommandRenderer<C> renderer) {
        Objects.requireNonNull(commandType, "commandType");
        Objects.requireNonNull(renderer, "renderer");
        if (commandType.isInterface()
                || java.lang.reflect.Modifier.isAbstract(commandType.getModifiers())) {
            throw new IllegalArgumentException("A concrete command class is required");
        }
        for (Entry<?> entry : RENDERERS) {
            if (entry.commandType == commandType) {
                throw new IllegalStateException(
                    "A renderer is already registered for " + commandType.getName());
            }
        }
        Entry<C> entry = new Entry<>(commandType, priority, renderer);
        RENDERERS.add(entry);
        return () -> RENDERERS.remove(entry);
    }

    /** Dispatches to the highest-priority, most-specific compatible renderer. */
    public static boolean submit(UiRenderCommand command, SpatialSurfaceSnapshot surface,
                                 SpatialUiSnapshot ui, PoseStack poseStack,
                                 SubmitNodeCollector collector) {
        Objects.requireNonNull(command, "command");
        Entry<?> selected = null;
        int selectedDistance = Integer.MAX_VALUE;
        for (Entry<?> candidate : RENDERERS) {
            if (!candidate.commandType.isInstance(command)) continue;
            int distance = inheritanceDistance(command.getClass(), candidate.commandType);
            if (selected == null || candidate.priority > selected.priority
                    || (candidate.priority == selected.priority && distance < selectedDistance)) {
                selected = candidate;
                selectedDistance = distance;
            }
        }
        if (selected == null) return false;
        selected.submit(command, surface, ui, poseStack, collector);
        return true;
    }

    /** Removes all registrations; intended for client teardown and isolated tests. */
    public static synchronized void clear() {
        RENDERERS.clear();
    }

    private static int inheritanceDistance(Class<?> concrete, Class<?> target) {
        if (concrete == target) return 0;
        ArrayDeque<Class<?>> queue = new ArrayDeque<>();
        ArrayDeque<Integer> distances = new ArrayDeque<>();
        Set<Class<?>> visited = new HashSet<>();
        queue.add(concrete);
        distances.add(0);
        while (!queue.isEmpty()) {
            Class<?> current = queue.removeFirst();
            int distance = distances.removeFirst();
            if (!visited.add(current)) continue;
            if (current == target) return distance;
            Class<?> parent = current.getSuperclass();
            if (parent != null) {
                queue.addLast(parent);
                distances.addLast(distance + 1);
            }
            for (Class<?> implemented : current.getInterfaces()) {
                queue.addLast(implemented);
                distances.addLast(distance + 1);
            }
        }
        return Integer.MAX_VALUE;
    }

    @FunctionalInterface
    public interface Registration extends AutoCloseable {
        @Override
        void close();
    }

    private static final class Entry<C extends UiRenderCommand> {
        private final Class<C> commandType;
        private final int priority;
        private final UiCommandRenderer<C> renderer;

        private Entry(Class<C> commandType, int priority, UiCommandRenderer<C> renderer) {
            this.commandType = commandType;
            this.priority = priority;
            this.renderer = renderer;
        }

        private void submit(UiRenderCommand command, SpatialSurfaceSnapshot surface,
                            SpatialUiSnapshot ui, PoseStack poseStack,
                            SubmitNodeCollector collector) {
            renderer.submit(commandType.cast(command), surface, ui, poseStack, collector);
        }
    }
}
