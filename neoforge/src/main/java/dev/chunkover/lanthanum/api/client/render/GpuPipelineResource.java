package dev.chunkover.lanthanum.api.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceId;

import java.util.Objects;

/**
 * Binds a stable Lanthanum resource identity to a native RenderPearl pipeline.
 *
 * <p>The supplied pipeline remains owned by the caller/Minecraft pipeline
 * cache. This wrapper does not close it. Compilation is resolved for the
 * active render-pass subpass because the compiled layout can depend on that
 * subpass. All compilation/cache access must happen on the render thread.</p>
 *
 * <p>Use this path when a descriptor cannot express the desired native state.
 * It deliberately accepts the complete RenderPearl pipeline rather than
 * restricting developers to Lanthanum's portable pipeline presets.</p>
 */
public final class GpuPipelineResource implements AutoCloseable {
    private final RenderResourceId id;
    private final RenderPipeline pipeline;

    private GpuPipelineResource(RenderResourceId id, RenderPipeline pipeline) {
        this.id = id;
        this.pipeline = pipeline;
    }

    public static GpuPipelineResource wrap(RenderResourceId id, RenderPipeline pipeline) {
        return new GpuPipelineResource(
            Objects.requireNonNull(id, "id"),
            Objects.requireNonNull(pipeline, "pipeline")
        );
    }

    public RenderResourceId id() {
        return id;
    }

    /** Returns the caller-owned native pipeline declaration. */
    public RenderPipeline pipeline() {
        return pipeline;
    }

    /** Resolves the compiled pipeline for the render pass's active subpass. */
    public CompiledRenderPipeline compiled(RenderPassLayout.Subpass subpass) {
        RenderSystem.assertOnRenderThread();
        return RenderSystem.getCompiledPipeline(pipeline, Objects.requireNonNull(subpass, "subpass"));
    }

    /** Returns the compiled pipeline if already available, without forcing compilation. */
    public CompiledRenderPipeline compiledIfAvailable(RenderPassLayout.Subpass subpass) {
        RenderSystem.assertOnRenderThread();
        return RenderSystem.getCompiledPipelineNullable(
            pipeline, Objects.requireNonNull(subpass, "subpass")
        );
    }

    /**
     * Releases only this non-owning wrapper. The native pipeline remains owned
     * by Minecraft's pipeline cache or by the resolver that supplied it.
     */
    @Override
    public void close() {
        // Deliberately non-owning.
    }
}
