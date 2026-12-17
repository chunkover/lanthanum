package dev.chunkover.lanthanum.api.client.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import dev.chunkover.lanthanum.core.render.resource.RenderPipelineDescriptor;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceId;
import net.minecraft.resources.Identifier;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * Creates a native Minecraft pipeline declaration from a portable pipeline
 * and its already-resolved shader pair.
 *
 * <p>This factory deliberately leaves vertex formats, bind-group layouts,
 * color-target/blend state, depth/stencil state, push constants, and other
 * native features to the supplied builder customizer. Those contracts vary
 * with the actual shader interface and render-pass attachments; guessing
 * them from a portable descriptor would produce pipelines that compile but
 * cannot be bound correctly.</p>
 *
 * <p>The returned pipeline is a declaration, not a compiled GPU object.
 * Minecraft compiles it for the active render-pass subpass when requested
 * through {@link GpuPipelineResource#compiled(
 * com.mojang.renderpearl.api.pipeline.RenderPassLayout.Subpass)}.</p>
 */
public final class GpuPipelineFactory {
    private GpuPipelineFactory() {
    }

    /**
     * Builds and wraps a native pipeline. The customizer receives the builder
     * after Lanthanum has applied its stable location, shader identifiers,
     * primitive topology, and supported culling intent.
     *
     * <p>Use the customizer to add the required vertex bindings and color
     * targets, bind-group layouts, depth/stencil state, and any backend-native
     * extensions. The callback may further modify any builder setting.</p>
     */
    public static GpuPipelineResource create(
        RenderPipelineDescriptor descriptor,
        ShaderSourceResolver.ResolvedPipelineShaders shaders,
        Consumer<RenderPipeline.Builder> customizer
    ) {
        Objects.requireNonNull(descriptor, "descriptor");
        Objects.requireNonNull(shaders, "shaders");
        Objects.requireNonNull(customizer, "customizer");
        if (!descriptor.id().equals(shaders.pipelineId())) {
            throw new IllegalArgumentException(
                "Resolved shader pair belongs to " + shaders.pipelineId()
                    + ", not " + descriptor.id()
            );
        }
        if (shaders.vertex().stage() != dev.chunkover.lanthanum.core.render.resource.ShaderDescriptor.Stage.VERTEX
            || shaders.fragment().stage() != dev.chunkover.lanthanum.core.render.resource.ShaderDescriptor.Stage.FRAGMENT) {
            throw new IllegalArgumentException("A native Minecraft pipeline requires vertex and fragment shaders");
        }
        if (!"main".equals(shaders.vertex().entryPoint())
            || !"main".equals(shaders.fragment().entryPoint())) {
            throw new IllegalArgumentException(
                "Minecraft RenderPipeline shader programs require the main entry point"
            );
        }
        if (descriptor.cullMode() == RenderPipelineDescriptor.CullMode.FRONT) {
            throw new IllegalArgumentException(
                "Minecraft RenderPipeline exposes culling as an enable/disable flag; front-face culling "
                    + "requires a lower-level backend pipeline"
            );
        }

        RenderPipeline.Builder builder = RenderPipeline.builder()
            .withLocation(pipelineIdentifier(descriptor.id()))
            .withVertexShader(shaderIdentifier(shaders.vertex().sourceId()))
            .withFragmentShader(shaderIdentifier(shaders.fragment().sourceId()))
            .withPrimitiveTopology(topology(descriptor.topology()))
            .withCull(descriptor.cullMode() == RenderPipelineDescriptor.CullMode.BACK);
        customizer.accept(builder);
        RenderPipeline pipeline = Objects.requireNonNull(
            builder.build(), "Native pipeline builder returned null"
        );
        return GpuPipelineResource.wrap(descriptor.id(), pipeline);
    }

    private static Identifier pipelineIdentifier(RenderResourceId id) {
        return Identifier.fromNamespaceAndPath(
            "lanthanum", id.namespace() + "/" + id.path()
        );
    }

    private static Identifier shaderIdentifier(RenderResourceId id) {
        return Identifier.fromNamespaceAndPath(id.namespace(), id.path());
    }

    private static PrimitiveTopology topology(RenderPipelineDescriptor.PrimitiveTopology topology) {
        return switch (topology) {
            case TRIANGLES -> PrimitiveTopology.TRIANGLES;
            case LINES -> PrimitiveTopology.LINES;
            case POINTS -> PrimitiveTopology.POINTS;
        };
    }
}
