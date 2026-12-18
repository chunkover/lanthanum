package dev.chunkover.lanthanum.api.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.IndexType;

import java.nio.ByteBuffer;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.OptionalLong;
import java.util.Set;

/**
 * Non-owning, validated convenience facade over a live Minecraft RenderPearl pass.
 *
 * <p>This is deliberately a thin command surface, not a widget renderer. It
 * exposes native pipeline binding, buffer and texture bindings, push constants,
 * viewport/scissor state, and direct/indirect draw operations. The underlying
 * pass remains owned and closed by the code that created it. This wrapper is
 * valid only for that pass's lifetime and for the GPU device active when
 * {@link #wrap(RenderPass)} is called. Do not cache it beyond the pass scope,
 * use it after the native pass is closed, or carry it across device replacement.
 * Callers can use {@link #nativePass()} for any RenderPearl operation not
 * wrapped here, but native references obtained there inherit the same lifetime
 * restrictions and cannot be invalidated by this facade.</p>
 */
public final class GpuRenderPass {
    private final RenderPass pass;
    private final GpuDevice device;
    private GpuResourceDependencySnapshot dependencies;
    private final Set<ResourceUse> referencedResources = new LinkedHashSet<>();

    private GpuRenderPass(RenderPass pass) {
        this.pass = pass;
        this.device = RenderSystem.getDevice();
    }

    public static GpuRenderPass wrap(RenderPass pass) {
        RenderSystem.assertOnRenderThread();
        return new GpuRenderPass(Objects.requireNonNull(pass, "pass"));
    }

    /**
     * Returns the borrowed native pass. Do not close it through this reference
     * or retain it beyond the creating pass's lifetime. Device and pass-lifetime
     * checks apply only when entering this facade; direct native calls bypass them.
     */
    public RenderPass nativePass() {
        ensureRenderThread();
        return pass;
    }

    /**
     * Attaches the logical resources used by this pass. The snapshot is checked
     * immediately and again before every subsequent facade operation, including
     * draw submission. This detects replacement between binding and drawing.
     * It does not pin resources or protect calls made through {@link #nativePass()}.
     */
    public GpuRenderPass trackDependencies(GpuResourceDependencySnapshot dependencies) {
        RenderSystem.assertOnRenderThread();
        ensureDevice();
        this.dependencies = Objects.requireNonNull(dependencies, "dependencies").requireCurrent();
        return this;
    }

    public GpuRenderPass bindPipeline(GpuPipelineResource pipeline) {
        ensureRenderThread();
        Objects.requireNonNull(pipeline, "pipeline");
        requireTracked(pipeline.id(), pipeline);
        pass.setPipeline(pipeline.compiled(pass.activeSubpass()));
        recordResourceUse(pipeline.id());
        return this;
    }

    public GpuRenderPass bindVertexBuffer(int slot, GpuBufferResource buffer) {
        ensureRenderThread();
        if (slot < 0) throw new IllegalArgumentException("slot must not be negative");
        GpuBufferResource resource = Objects.requireNonNull(buffer, "buffer");
        requireTracked(resource.id(), resource);
        requireUsage(resource, dev.chunkover.lanthanum.core.render.resource.BufferUsage.VERTEX, "vertex");
        pass.setVertexBuffer(slot, resource.slice());
        recordResourceUse(resource.id());
        return this;
    }

    public GpuRenderPass bindIndexBuffer(GpuBufferResource buffer, IndexType indexType) {
        ensureRenderThread();
        GpuBufferResource resource = Objects.requireNonNull(buffer, "buffer");
        requireTracked(resource.id(), resource);
        requireUsage(resource, dev.chunkover.lanthanum.core.render.resource.BufferUsage.INDEX, "index");
        pass.setIndexBuffer(
            resource.nativeBuffer(),
            Objects.requireNonNull(indexType, "indexType")
        );
        recordResourceUse(resource.id());
        return this;
    }

    public GpuRenderPass bindTexture(String name, GpuTextureResource texture) {
        ensureRenderThread();
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(texture, "texture");
        requireTracked(texture.id(), texture);
        if (!texture.descriptor().hasUsage(dev.chunkover.lanthanum.core.render.resource.TextureUsage.SAMPLED)) {
            throw new IllegalArgumentException("Texture is not declared for sampled usage: " + texture.id());
        }
        pass.setUniform(name, texture.textureView(), texture.sampler());
        recordResourceUse(texture.id());
        return this;
    }

    public GpuRenderPass bindTextureInput(String name, GpuTextureResource texture) {
        ensureRenderThread();
        Objects.requireNonNull(name, "name");
        GpuTextureResource resource = Objects.requireNonNull(texture, "texture");
        requireTracked(resource.id(), resource);
        if (!resource.descriptor().hasUsage(dev.chunkover.lanthanum.core.render.resource.TextureUsage.RENDER_ATTACHMENT)) {
            throw new IllegalArgumentException("Texture is not declared as a render attachment: " + resource.id());
        }
        pass.setUniform(name, resource.textureView());
        recordResourceUse(resource.id());
        return this;
    }

    public GpuRenderPass bindUniformBuffer(String name, GpuBufferResource buffer) {
        ensureRenderThread();
        GpuBufferResource resource = Objects.requireNonNull(buffer, "buffer");
        requireTracked(resource.id(), resource);
        requireUsage(resource, dev.chunkover.lanthanum.core.render.resource.BufferUsage.UNIFORM, "uniform");
        pass.setUniform(Objects.requireNonNull(name, "name"), resource.nativeBuffer());
        recordResourceUse(resource.id());
        return this;
    }

    public GpuRenderPass bindUniformBuffer(String name, GpuBufferResource buffer,
                                           long offsetBytes, long sizeBytes) {
        ensureRenderThread();
        GpuBufferResource resource = Objects.requireNonNull(buffer, "buffer");
        requireTracked(resource.id(), resource);
        requireUsage(resource, dev.chunkover.lanthanum.core.render.resource.BufferUsage.UNIFORM, "uniform");
        pass.setUniform(Objects.requireNonNull(name, "name"), resource.slice(offsetBytes, sizeBytes));
        recordResourceUse(resource.id());
        return this;
    }

    public GpuRenderPass pushConstants(ByteBuffer constants) {
        ensureRenderThread();
        ByteBuffer copy = Objects.requireNonNull(constants, "constants").duplicate();
        pass.pushConstants(copy);
        return this;
    }

    public GpuRenderPass viewport(int x, int y, int width, int height) {
        ensureRenderThread();
        requireArea(width, height);
        pass.setViewport(x, y, width, height);
        return this;
    }

    public GpuRenderPass scissor(int x, int y, int width, int height) {
        ensureRenderThread();
        requireArea(width, height);
        pass.enableScissor(x, y, width, height);
        return this;
    }

    public GpuRenderPass disableScissor() {
        ensureRenderThread();
        pass.disableScissor();
        return this;
    }

    public GpuRenderPass draw(int vertexCount, int instanceCount, int firstVertex, int firstInstance) {
        ensureRenderThread();
        requireNonNegative(vertexCount, "vertexCount");
        requireNonNegative(instanceCount, "instanceCount");
        requireNonNegative(firstVertex, "firstVertex");
        requireNonNegative(firstInstance, "firstInstance");
        pass.draw(vertexCount, instanceCount, firstVertex, firstInstance);
        return this;
    }

    public GpuRenderPass drawIndexed(int indexCount, int instanceCount, int firstIndex,
                                     int vertexOffset, int firstInstance) {
        ensureRenderThread();
        requireNonNegative(indexCount, "indexCount");
        requireNonNegative(instanceCount, "instanceCount");
        requireNonNegative(firstIndex, "firstIndex");
        requireNonNegative(firstInstance, "firstInstance");
        pass.drawIndexed(indexCount, instanceCount, firstIndex, vertexOffset, firstInstance);
        return this;
    }

    public GpuRenderPass drawIndirect(GpuBufferResource commands, long offsetBytes,
                                      long sizeBytes, int drawCount) {
        ensureRenderThread();
        requireNonNegative(drawCount, "drawCount");
        GpuBufferResource resource = Objects.requireNonNull(commands, "commands");
        requireTracked(resource.id(), resource);
        requireUsage(resource, dev.chunkover.lanthanum.core.render.resource.BufferUsage.INDIRECT, "indirect");
        pass.drawIndirect(resource.slice(offsetBytes, sizeBytes), drawCount);
        recordResourceUse(resource.id());
        return this;
    }

    public GpuRenderPass drawIndexedIndirect(GpuBufferResource commands, long offsetBytes,
                                             long sizeBytes, int drawCount) {
        ensureRenderThread();
        requireNonNegative(drawCount, "drawCount");
        GpuBufferResource resource = Objects.requireNonNull(commands, "commands");
        requireTracked(resource.id(), resource);
        requireUsage(resource, dev.chunkover.lanthanum.core.render.resource.BufferUsage.INDIRECT, "indirect");
        pass.drawIndexedIndirect(resource.slice(offsetBytes, sizeBytes), drawCount);
        recordResourceUse(resource.id());
        return this;
    }

    /**
     * Returns the distinct logical resources successfully bound through this
     * facade, in first-use order. This is diagnostic/use-set information only:
     * it does not retain native handles, pin resources, or prove GPU completion.
     * Calls through {@link #nativePass()} are not included.
     */
    public List<dev.chunkover.lanthanum.core.render.resource.RenderResourceId> referencedResourceIds() {
        ensureRenderThread();
        return referencedResources.stream().map(ResourceUse::id).distinct().toList();
    }

    /**
     * Returns distinct successful facade bindings with their captured
     * store-local generation when the resource was included in the tracked
     * dependency snapshot. Empty generations denote uncaptured/application-owned
     * resources; this remains inventory data, not a lifetime lease.
     */
    public List<ResourceUse> referencedResources() {
        ensureRenderThread();
        return List.copyOf(referencedResources);
    }

    private void recordResourceUse(dev.chunkover.lanthanum.core.render.resource.RenderResourceId id) {
        OptionalLong generation = dependencies == null
            ? OptionalLong.empty()
            : dependencies.generationOf(id);
        referencedResources.add(new ResourceUse(id, generation));
    }

    /** Logical resource identity observed by a successful facade binding. */
    public record ResourceUse(
        dev.chunkover.lanthanum.core.render.resource.RenderResourceId id,
        OptionalLong generation
    ) {
        public ResourceUse {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(generation, "generation");
        }
    }

    private void requireTracked(dev.chunkover.lanthanum.core.render.resource.RenderResourceId id,
                                Object resource) {
        if (dependencies != null) dependencies.requireResource(id, resource);
    }

    private static void requireUsage(GpuBufferResource resource,
                                     dev.chunkover.lanthanum.core.render.resource.BufferUsage usage,
                                     String role) {
        if (!resource.descriptor().hasUsage(usage)) {
            throw new IllegalArgumentException(
                "Buffer is not declared for " + role + " usage: " + resource.id()
            );
        }
    }

    private static void requireArea(int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("width and height must be positive");
        }
    }

    private static void requireNonNegative(int value, String name) {
        if (value < 0) throw new IllegalArgumentException(name + " must not be negative");
    }

    private void ensureRenderThread() {
        RenderSystem.assertOnRenderThread();
        ensureDevice();
        if (dependencies != null) {
            dependencies.requireCurrent();
        }
    }

    private void ensureDevice() {
        if (RenderSystem.getDevice() != device) {
            throw new IllegalStateException(
                "Render pass belongs to a GPU device that is no longer active"
            );
        }
    }
}
