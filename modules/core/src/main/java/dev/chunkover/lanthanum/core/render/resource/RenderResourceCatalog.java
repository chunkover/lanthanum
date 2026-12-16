package dev.chunkover.lanthanum.core.render.resource;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Thread-safe catalog of immutable resource declarations.
 *
 * <p>The catalog owns declarations only. It does not allocate or release
 * native resources. A loader adapter can capture a stable {@link Snapshot}
 * during extraction and reconcile it with its own GPU resource store during
 * a valid render/resource-reload phase.</p>
 */
public final class RenderResourceCatalog {
    private final Map<RenderResourceId, RenderResourceDescriptor> descriptors =
        new LinkedHashMap<>();

    /**
     * Registers a descriptor. IDs are unique until the returned registration
     * is closed. A registration can safely be closed more than once.
     */
    public synchronized Registration register(RenderResourceDescriptor descriptor) {
        Objects.requireNonNull(descriptor, "descriptor");
        RenderResourceId id = Objects.requireNonNull(descriptor.id(), "descriptor.id");
        if (descriptors.containsKey(id)) {
            throw new IllegalStateException("A render resource is already registered: " + id);
        }
        descriptors.put(id, descriptor);
        return new Registration(this, descriptor);
    }

    public synchronized Optional<RenderResourceDescriptor> find(RenderResourceId id) {
        return Optional.ofNullable(descriptors.get(Objects.requireNonNull(id, "id")));
    }

    /** Captures the current declarations in deterministic registration order. */
    public synchronized Snapshot snapshot() {
        return new Snapshot(new ArrayList<>(descriptors.values()));
    }

    public synchronized int size() {
        return descriptors.size();
    }

    private synchronized void unregister(RenderResourceDescriptor descriptor) {
        descriptors.remove(descriptor.id(), descriptor);
    }

    public static final class Registration implements AutoCloseable {
        private final RenderResourceCatalog owner;
        private final RenderResourceDescriptor descriptor;
        private boolean closed;

        private Registration(RenderResourceCatalog owner, RenderResourceDescriptor descriptor) {
            this.owner = owner;
            this.descriptor = descriptor;
        }

        @Override
        public synchronized void close() {
            if (closed) return;
            closed = true;
            owner.unregister(descriptor);
        }
    }

    /** Immutable view of the catalog at one point in time. */
    public record Snapshot(List<RenderResourceDescriptor> descriptors) {
        public Snapshot {
            descriptors = List.copyOf(Objects.requireNonNull(descriptors, "descriptors"));
            Map<RenderResourceId, RenderResourceDescriptor> unique = new LinkedHashMap<>();
            for (RenderResourceDescriptor descriptor : descriptors) {
                Objects.requireNonNull(descriptor, "descriptor");
                RenderResourceId id = Objects.requireNonNull(descriptor.id(), "descriptor.id");
                if (unique.putIfAbsent(id, descriptor) != null) {
                    throw new IllegalArgumentException("Duplicate resource ID in snapshot: " + id);
                }
            }
        }

        public Optional<RenderResourceDescriptor> find(RenderResourceId id) {
            Objects.requireNonNull(id, "id");
            return descriptors.stream().filter(value -> value.id().equals(id)).findFirst();
        }

        public int size() {
            return descriptors.size();
        }
    }
}
