package dev.chunkover.lanthanum.core.render.resource;

import java.util.Objects;
import java.util.Optional;

/**
 * Backend-neutral declaration of a programmable render pipeline.
 *
 * <p>The shader IDs identify shader resources in the render resource catalog.
 * This descriptor expresses common fixed-function intent without exposing a
 * graphics API or a live GPU object. An optional vertex-layout reference
 * describes portable attribute bindings. Loader-native pipeline extensions
 * remain available for features not represented here; this descriptor is not
 * intended to be the ceiling of what a renderer can express.</p>
 */
public record RenderPipelineDescriptor(
    RenderResourceId id,
    RenderResourceId vertexShader,
    RenderResourceId fragmentShader,
    PrimitiveTopology topology,
    BlendMode blendMode,
    DepthTest depthTest,
    boolean depthWrite,
    CullMode cullMode,
    Optional<RenderResourceId> vertexLayout
) implements RenderResourceDescriptor {
    public RenderPipelineDescriptor {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(vertexShader, "vertexShader");
        Objects.requireNonNull(fragmentShader, "fragmentShader");
        Objects.requireNonNull(topology, "topology");
        Objects.requireNonNull(blendMode, "blendMode");
        Objects.requireNonNull(depthTest, "depthTest");
        Objects.requireNonNull(cullMode, "cullMode");
        vertexLayout = Objects.requireNonNull(vertexLayout, "vertexLayout");
    }

    /** Backwards-compatible constructor for pipelines using backend defaults. */
    public RenderPipelineDescriptor(
        RenderResourceId id,
        RenderResourceId vertexShader,
        RenderResourceId fragmentShader,
        PrimitiveTopology topology,
        BlendMode blendMode,
        DepthTest depthTest,
        boolean depthWrite,
        CullMode cullMode
    ) {
        this(id, vertexShader, fragmentShader, topology, blendMode, depthTest,
            depthWrite, cullMode, Optional.empty());
    }

    /** Primitive assembly requested by this pipeline. */
    public enum PrimitiveTopology {
        TRIANGLES,
        LINES,
        POINTS
    }

    /** Common blend presets; native extensions can expose arbitrary blend state. */
    public enum BlendMode {
        OPAQUE,
        ALPHA,
        ADDITIVE,
        MULTIPLICATIVE
    }

    /** Depth comparison requested by this pipeline. */
    public enum DepthTest {
        DISABLED,
        NEVER,
        LESS,
        LESS_OR_EQUAL,
        EQUAL,
        GREATER_OR_EQUAL,
        GREATER,
        ALWAYS
    }

    /** Face-culling policy requested by this pipeline. */
    public enum CullMode {
        NONE,
        FRONT,
        BACK
    }
}
