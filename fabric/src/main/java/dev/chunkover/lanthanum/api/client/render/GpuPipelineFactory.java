package dev.chunkover.lanthanum.api.client.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import dev.chunkover.lanthanum.core.render.resource.RenderPipelineDescriptor;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceId;
import dev.chunkover.lanthanum.core.render.resource.ShaderDescriptor;
import dev.chunkover.lanthanum.core.render.resource.VertexLayoutDescriptor;
import net.minecraft.resources.Identifier;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Creates a native Minecraft pipeline declaration from a portable pipeline
 * and its already-resolved shader pair.
 *
 * <p>Portable blend and depth intent is translated to RenderPearl state.
 * Shader-interface-dependent state such as vertex bindings, bind-group
 * layouts, attachment formats, write masks, and push constants remains
 * configurable through the native builder callback. This keeps the portable
 * descriptor useful without turning it into a ceiling on native rendering.</p>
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
     * Builds a pipeline with an explicit native vertex format and the
     * primitive mode corresponding to the portable topology.
     */
    public static GpuPipelineResource create(
        RenderPipelineDescriptor descriptor,
        ShaderSourceResolver.ResolvedPipelineShaders shaders,
        VertexFormat vertexFormat
    ) {
        return create(descriptor, shaders, vertexFormat, builder -> { });
    }

    /**
     * Builds a pipeline with an explicit native vertex format, then applies
     * the caller's native customizations. The customizer runs after the
     * format is installed and may replace it.
     */
    public static GpuPipelineResource create(
        RenderPipelineDescriptor descriptor,
        ShaderSourceResolver.ResolvedPipelineShaders shaders,
        VertexFormat vertexFormat,
        Consumer<RenderPipeline.Builder> customizer
    ) {
        Objects.requireNonNull(vertexFormat, "vertexFormat");
        Objects.requireNonNull(customizer, "customizer");
        return create(descriptor, shaders, builder -> {
            builder.withVertexBinding(0, vertexFormat);
            customizer.accept(builder);
        });
    }

    /**
     * Builds a pipeline from a portable multi-binding vertex layout and the
     * corresponding native Minecraft formats. The native formats are supplied
     * per binding because Minecraft owns the concrete element encoding while
     * Lanthanum's layout remains backend-neutral.
     */
    public static GpuPipelineResource create(
        RenderPipelineDescriptor descriptor,
        ShaderSourceResolver.ResolvedPipelineShaders shaders,
        VertexLayoutDescriptor layout,
        Map<Integer, VertexFormat> vertexFormats
    ) {
        return create(descriptor, shaders, layout, vertexFormats, builder -> { });
    }

    /**
     * Multi-binding variant with full native pipeline customization.
     */
    public static GpuPipelineResource create(
        RenderPipelineDescriptor descriptor,
        ShaderSourceResolver.ResolvedPipelineShaders shaders,
        VertexLayoutDescriptor layout,
        Map<Integer, VertexFormat> vertexFormats,
        Consumer<RenderPipeline.Builder> customizer
    ) {
        Objects.requireNonNull(descriptor, "descriptor");
        Objects.requireNonNull(layout, "layout");
        Objects.requireNonNull(vertexFormats, "vertexFormats");
        Objects.requireNonNull(customizer, "customizer");
        if (descriptor.vertexLayout().isEmpty() || !descriptor.vertexLayout().get().equals(layout.id())) {
            throw new IllegalArgumentException("Vertex layout " + layout.id()
                + " does not match pipeline reference " + descriptor.vertexLayout());
        }
        Map<Integer, VertexFormat> formats = Map.copyOf(vertexFormats);
        Set<Integer> expectedBindings = layout.bindings().stream()
            .map(VertexLayoutDescriptor.Binding::index).collect(Collectors.toSet());
        if (!formats.keySet().equals(expectedBindings)) {
            throw new IllegalArgumentException("Native vertex format binding indices " + formats.keySet()
                + " do not match portable layout bindings " + expectedBindings);
        }
        formats.forEach((index, format) -> {
            Objects.requireNonNull(format, "vertex format for binding " + index);
        });
        return create(descriptor, shaders, builder -> {
            formats.forEach(builder::withVertexBinding);
            customizer.accept(builder);
        });
    }
    /**
     * Builds and wraps a native pipeline. The customizer receives the builder
     * after Lanthanum has applied its portable state. It can replace any
     * setting or add any native pipeline feature supported by Minecraft.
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
        if (shaders.vertex().stage() != ShaderDescriptor.Stage.VERTEX
            || shaders.fragment().stage() != ShaderDescriptor.Stage.FRAGMENT) {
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
            .withCull(descriptor.cullMode() == RenderPipelineDescriptor.CullMode.BACK)
            .withColorTargetState(colorTarget(descriptor.blendMode()))
            .withDepthStencilState(depthStencil(descriptor.depthTest(), descriptor.depthWrite()));
        applyShaderDefines(builder, shaders);
        customizer.accept(builder);
        RenderPipeline pipeline = Objects.requireNonNull(
            builder.build(), "Native pipeline builder returned null"
        );
        return GpuPipelineResource.wrap(descriptor.id(), pipeline);
    }

    private static void applyShaderDefines(RenderPipeline.Builder builder, ShaderSourceResolver.ResolvedPipelineShaders shaders) {
        Map<String, String> defines = new LinkedHashMap<>(shaders.vertex().defines());
        shaders.fragment().defines().forEach((name, value) -> {
            String previous = defines.putIfAbsent(name, value);
            if (previous != null && !previous.equals(value)) {
                throw new IllegalArgumentException("Vertex and fragment shaders define " + name + " differently: " + previous + " vs " + value);
            }
        });
        defines.forEach((name, value) -> applyShaderDefine(builder, name, value));
    }

    private static void applyShaderDefine(RenderPipeline.Builder builder, String name, String value) {
        if (value.isEmpty()) {
            builder.withShaderDefine(name);
            return;
        }
        try {
            builder.withShaderDefine(name, Integer.parseInt(value));
            return;
        } catch (NumberFormatException ignored) {
            // Minecraft exposes integer and float valued define overloads.
        }
        try {
            float numericValue = Float.parseFloat(value);
            if (!Float.isFinite(numericValue)) {
                throw new IllegalArgumentException("Shader define must be finite: " + name + "=" + value);
            }
            builder.withShaderDefine(name, numericValue);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Minecraft RenderPipeline only supports flag, integer, and float shader defines; cannot translate " + name + "=" + value, exception);
        }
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

    private static ColorTargetState colorTarget(RenderPipelineDescriptor.BlendMode mode) {
        return switch (mode) {
            case OPAQUE -> ColorTargetState.DEFAULT;
            case ALPHA -> new ColorTargetState(BlendFunction.TRANSLUCENT);
            case ADDITIVE -> new ColorTargetState(BlendFunction.ADDITIVE);
            case MULTIPLICATIVE -> new ColorTargetState(new BlendFunction(
                BlendFactor.DST_COLOR,
                BlendFactor.ZERO,
                BlendFactor.ZERO,
                BlendFactor.ONE
            ));
        };
    }

    private static DepthStencilState depthStencil(
        RenderPipelineDescriptor.DepthTest test,
        boolean writeDepth
    ) {
        CompareOp compare = switch (test) {
            case DISABLED, ALWAYS -> CompareOp.ALWAYS_PASS;
            case NEVER -> CompareOp.NEVER_PASS;
            case LESS -> CompareOp.LESS_THAN;
            case LESS_OR_EQUAL -> CompareOp.LESS_THAN_OR_EQUAL;
            case EQUAL -> CompareOp.EQUAL;
            case GREATER_OR_EQUAL -> CompareOp.GREATER_THAN_OR_EQUAL;
            case GREATER -> CompareOp.GREATER_THAN;
        };
        return new DepthStencilState(compare, writeDepth);
    }
}
