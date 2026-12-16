package dev.chunkover.lanthanum.api.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.chunkover.lanthanum.core.render.SpatialSurfaceSnapshot;
import dev.chunkover.lanthanum.core.render.SpatialUiSnapshot;
import dev.chunkover.lanthanum.core.ui.render.UiRenderCommand;
import net.minecraft.client.renderer.SubmitNodeCollector;

/**
 * Loader-local rendering adapter for a custom backend-neutral UI command.
 *
 * <p>The public contract intentionally has the same name and signature on
 * Fabric and NeoForge. Its implementation and registration lifecycle remain
 * inside the selected loader module. Submit through Minecraft's deferred
 * collector; never issue immediate GPU calls from this callback.</p>
 *
 * @param <C> immutable custom command type
 */
@FunctionalInterface
public interface UiCommandRenderer<C extends UiRenderCommand> {
    void submit(C command, SpatialSurfaceSnapshot surface, SpatialUiSnapshot ui,
                PoseStack poseStack, SubmitNodeCollector collector);
}
