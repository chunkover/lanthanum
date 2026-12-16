package dev.chunkover.lanthanum.core.render.resource;

import java.util.Objects;
import java.util.Set;

/** Immutable texture requirements; allocation and ownership remain backend responsibilities. */
public record TextureDescriptor(
    RenderResourceId id, int width, int height, TextureFormat format,
    TextureSampling sampling, boolean mipmapped, Set<TextureUsage> usages
) implements RenderResourceDescriptor {
    public TextureDescriptor {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(format, "format");
        Objects.requireNonNull(sampling, "sampling");
        usages = Set.copyOf(Objects.requireNonNull(usages, "usages"));
        if (width <= 0) throw new IllegalArgumentException("Texture width must be positive");
        if (height <= 0) throw new IllegalArgumentException("Texture height must be positive");
        if (format == TextureFormat.DEPTH32_FLOAT && mipmapped) {
            throw new IllegalArgumentException("Depth textures cannot request mipmaps");
        }
        if (usages.isEmpty()) throw new IllegalArgumentException("A texture must declare at least one usage");
    }

    /** Backwards-compatible defaults: sampled + copy destination, plus depth attachment. */
    public TextureDescriptor(RenderResourceId id, int width, int height,
                             TextureFormat format, TextureSampling sampling, boolean mipmapped) {
        this(id, width, height, format, sampling, mipmapped, defaultUsages(format));
    }

    private static Set<TextureUsage> defaultUsages(TextureFormat format) {
        Objects.requireNonNull(format, "format");
        return format == TextureFormat.DEPTH32_FLOAT
            ? Set.of(TextureUsage.SAMPLED, TextureUsage.COPY_DESTINATION, TextureUsage.RENDER_ATTACHMENT)
            : Set.of(TextureUsage.SAMPLED, TextureUsage.COPY_DESTINATION);
    }

    public boolean isDepthTexture() { return format == TextureFormat.DEPTH32_FLOAT; }
    public boolean hasUsage(TextureUsage usage) { return usages.contains(Objects.requireNonNull(usage, "usage")); }
}
