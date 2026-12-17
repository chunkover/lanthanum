package dev.chunkover.lanthanum.api.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.chunkover.lanthanum.core.render.resource.MaterialDescriptor;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceId;
import dev.chunkover.lanthanum.core.render.resource.TextureUsage;

import java.util.List;
import java.util.Objects;

/**
 * Non-owning resolution of a material declaration to live GPU resources.
 *
 * <p>This class deliberately does not allocate, cache, or own pipelines,
 * textures, buffers, or render passes. Resolve it against the application's
 * resource stores, then bind it during a compatible live pass. Applications
 * remain free to bypass this helper and issue arbitrary native commands.</p>
 */
public final class GpuMaterialResource implements AutoCloseable {
    private final MaterialDescriptor descriptor;
    private final GpuPipelineResource pipeline;
    private final List<TextureBinding> textures;
    private final GpuMaterialUniformBlock uniformBlock;
    private final String uniformBlockName;
    private boolean closed;

    private GpuMaterialResource(MaterialDescriptor descriptor, GpuPipelineResource pipeline,
                                List<TextureBinding> textures,
                                GpuMaterialUniformBlock uniformBlock, String uniformBlockName) {
        this.descriptor = descriptor;
        this.pipeline = pipeline;
        this.textures = List.copyOf(textures);
        this.uniformBlock = uniformBlock;
        this.uniformBlockName = uniformBlockName;
    }

    /**
     * Resolves every declared dependency up front. Missing or mismatched
     * resources fail here rather than halfway through a draw call.
     */
    public static GpuMaterialResource resolve(
        MaterialDescriptor descriptor,
        GpuPipelineResource pipeline,
        GpuTextureResourceStore textureStore,
        GpuMaterialUniformBlock uniformBlock,
        String uniformBlockName
    ) {
        Objects.requireNonNull(descriptor, "descriptor");
        Objects.requireNonNull(pipeline, "pipeline");
        Objects.requireNonNull(textureStore, "textureStore");
        Objects.requireNonNull(uniformBlock, "uniformBlock");
        Objects.requireNonNull(uniformBlockName, "uniformBlockName");
        if (uniformBlockName.isBlank()) {
            throw new IllegalArgumentException("uniformBlockName must not be blank");
        }
        RenderSystem.assertOnRenderThread();

        if (!descriptor.pipeline().equals(pipeline.id())) {
            throw new IllegalArgumentException(
                "Resolved pipeline " + pipeline.id() + " does not match material pipeline "
                    + descriptor.pipeline()
            );
        }

        List<TextureBinding> bindings = descriptor.textures().stream().map(binding -> {
            GpuTextureResource texture = textureStore.find(binding.texture())
                .orElseThrow(() -> new IllegalArgumentException(
                    "Material texture is not realized: " + binding.texture()
                ));
            if (!texture.descriptor().hasUsage(TextureUsage.SAMPLED)) {
                throw new IllegalArgumentException(
                    "Material texture is not declared for sampled usage: " + binding.texture()
                );
            }
            // Access now to fail early if the native sampler was not created.
            texture.sampler();
            return new TextureBinding(binding.slot(), texture);
        }).toList();

        // A block must at least have the exact packed member offsets expected
        // by this material. The block size is also checked to catch trailing
        // layout differences.
        var packed = dev.chunkover.lanthanum.core.render.resource.MaterialUniformBlock.pack(descriptor);
        if (packed.sizeBytes() != uniformBlock.sizeBytes()
            || !packed.offsets().equals(uniformBlock.offsets())) {
            throw new IllegalArgumentException(
                "Uniform block layout does not match material " + descriptor.id()
            );
        }

        return new GpuMaterialResource(
            descriptor, pipeline, bindings, uniformBlock, uniformBlockName
        );
    }

    public RenderResourceId id() {
        return descriptor.id();
    }

    public MaterialDescriptor descriptor() {
        return descriptor;
    }

    /** Binds this material's pipeline, sampled textures, and parameter block. */
    public GpuRenderPass bind(GpuRenderPass pass) {
        RenderSystem.assertOnRenderThread();
        ensureOpen();
        GpuRenderPass target = Objects.requireNonNull(pass, "pass").bindPipeline(pipeline);
        for (TextureBinding binding : textures) {
            target.bindTexture(binding.slot(), binding.texture());
        }
        uniformBlock.bind(target, uniformBlockName);
        return target;
    }

    /**
     * Invalidates this binding wrapper without closing its borrowed dependencies.
     * Resource-store replacement and shutdown call this before dependent GPU
     * resources are retired, preventing stale cached materials from being bound.
     */
    @Override
    public void close() {
        RenderSystem.assertOnRenderThread();
        closed = true;
    }

    boolean isOpen() {
        return !closed;
    }

    private void ensureOpen() {
        if (closed) {
            throw new IllegalStateException("GPU material resource is closed: " + descriptor.id());
        }
    }

    private record TextureBinding(String slot, GpuTextureResource texture) {}
}
