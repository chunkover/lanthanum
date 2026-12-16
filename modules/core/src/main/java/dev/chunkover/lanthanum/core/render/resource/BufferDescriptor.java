package dev.chunkover.lanthanum.core.render.resource;

import java.util.Objects;
import java.util.Set;

/**
 * Immutable declaration for a byte-addressable GPU buffer.
 *
 * <p>One allocation may serve several roles (for example, both vertex and
 * copy destination). The declaration contains no backend handles.</p>
 */
public record BufferDescriptor(
    RenderResourceId id,
    long sizeBytes,
    Set<BufferUsage> usages
) implements RenderResourceDescriptor {
    public BufferDescriptor {
        Objects.requireNonNull(id, "id");
        usages = Set.copyOf(Objects.requireNonNull(usages, "usages"));
        if (sizeBytes <= 0) throw new IllegalArgumentException("Buffer size must be positive");
        if (usages.isEmpty()) throw new IllegalArgumentException("A buffer must declare at least one usage");
    }

    public boolean hasUsage(BufferUsage usage) {
        return usages.contains(Objects.requireNonNull(usage, "usage"));
    }
}
