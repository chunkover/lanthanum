package dev.chunkover.lanthanum.fabric.api;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.chunkover.lanthanum.core.render.SpatialSurfaceSnapshot;
import dev.chunkover.lanthanum.core.render.SpatialUiSnapshot;
import dev.chunkover.lanthanum.core.ui.render.UiRenderCommand;
import net.minecraft.client.renderer.SubmitNodeCollector;

/**
 * Fabric-side renderer extension for a custom backend-neutral UI command type.
 *
 * <p>Implementations are invoked during the world submit phase, with the
 * surface transform already present on {@code poseStack}. Submit work through
 * Minecraft's deferred collector; do not issue immediate GPU calls. Any data
 * captured by deferred callbacks must be immutable and independent of live
 * world, scene, or UI objects.</p>
 *
 * @param <C> custom immutable command type
 */
@FunctionalInterface
public interface FabricUiCommandRenderer<C extends UiRenderCommand> {
    void submit(C command, SpatialSurfaceSnapshot surface, SpatialUiSnapshot ui,
                PoseStack poseStack, SubmitNodeCollector collector);
}
