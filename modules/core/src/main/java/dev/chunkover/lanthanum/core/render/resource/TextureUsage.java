package dev.chunkover.lanthanum.core.render.resource;

/** Declared access capabilities for a backend-owned texture allocation. */
public enum TextureUsage {
    /** The texture may be bound as a sampled shader resource. */
    SAMPLED,
    /** The texture may be the destination of pixel uploads or buffer copies. */
    COPY_DESTINATION,
    /** The texture may be the source of texture or buffer copies. */
    COPY_SOURCE,
    /** The texture may be attached to a render pass as a color or depth target. */
    RENDER_ATTACHMENT
}
