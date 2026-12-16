package dev.chunkover.lanthanum.core.render.resource;

import java.util.Objects;

/**
 * Immutable description of a texture requirement, not a live texture object.
 *
 * <p>Descriptors may be shared by extracted frame data. Actual allocation,
 * upload, synchronization, reload handling, and retirement belong to the
 * active loader renderer.</p>
 */
public record TextureDescriptor(
    RenderResourceId id,
    int width,
    int height,
    TextureFormat format,
    TextureSampling sampling,
    boolean mipmapped
) implements RenderResourceDescriptor {
    public TextureDescriptor {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(format, "format");
        Objects.requireNonNull(sampling, "sampling");
        if (width <= 0) throw new IllegalArgumentException("Texture width must be positive");
        if (height <= 0) throw new IllegalArgumentException("Texture height must be positive");
        if (format == TextureFormat.DEPTH32_FLOAT && mipmapped) {
            throw new IllegalArgumentException("Depth textures cannot request mipmaps");
        }
    }

    public boolean isDepthTexture() {
        return format == TextureFormat.DEPTH32_FLOAT;
    }
}
