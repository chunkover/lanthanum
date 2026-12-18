package dev.chunkover.lanthanum.api.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceId;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalLong;

/**
 * Point-in-time snapshot of the realized GPU resources consumed by an operation.
 *
 * <p>The snapshot retains logical references and realization identities, not
 * ownership of GPU resources. It can detect replacement before a consumer
 * submits work, but it does not pin resources or prevent later reconciliation.</p>
 */
public final class GpuResourceDependencySnapshot {
    private final List<Dependency> dependencies;

    private GpuResourceDependencySnapshot(List<Dependency> dependencies) {
        this.dependencies = List.copyOf(dependencies);
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Number of distinct logical resources captured by this snapshot. */
    public int size() {
        return dependencies.size();
    }

    /** Returns true only while every captured realization is still current. */
    public boolean isCurrent() {
        RenderSystem.assertOnRenderThread();
        return staleDependencies().isEmpty();
    }

    /**
     * Requires every captured realization to remain current.
     *
     * @return this snapshot for fluent validation at a render-use boundary
     * @throws IllegalStateException when one or more dependencies were replaced,
     *                                removed, or invalidated
     */
    public GpuResourceDependencySnapshot requireCurrent() {
        List<RenderResourceId> stale = staleDependencies();
        if (!stale.isEmpty()) {
            throw new IllegalStateException("GPU resource dependencies are stale: " + stale);
        }
        return this;
    }

    /**
     * Returns IDs whose captured realization is no longer current, preserving
     * capture order. An empty list means the snapshot passed this point-in-time
     * validation; it is not a lock or a lifetime guarantee.
     */
    public List<RenderResourceId> staleDependencies() {
        RenderSystem.assertOnRenderThread();
        List<RenderResourceId> stale = new ArrayList<>();
        for (Dependency dependency : dependencies) {
            if (!dependency.isCurrent()) stale.add(dependency.id());
        }
        return List.copyOf(stale);
    }

    /**
     * Validates the supplied realization when its logical ID is part of this
     * snapshot. Uncaptured IDs are allowed so callers can mix catalog-managed
     * resources with application-owned resources such as standalone uniform blocks.
     *
     * @throws IllegalStateException if the captured realization is stale or the
     *                                supplied wrapper is not that realization
     */
    public void requireResource(RenderResourceId id, Object resource) {
        RenderSystem.assertOnRenderThread();
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(resource, "resource");
        requireCurrent();
        for (Dependency dependency : dependencies) {
            if (dependency.id().equals(id)) {
                if (!dependency.matches(resource)) {
                    throw new IllegalStateException(
                        "GPU resource does not match the captured realization: " + id
                    );
                }
                return;
            }
        }
    }

    /**
     * Returns the captured store-local realization generation for an ID,
     * or empty when the ID is not part of this snapshot.
     */
    public OptionalLong generationOf(RenderResourceId id) {
        RenderSystem.assertOnRenderThread();
        Objects.requireNonNull(id, "id");
        for (Dependency dependency : dependencies) {
            if (dependency.id().equals(id)) return OptionalLong.of(dependency.generation());
        }
        return OptionalLong.empty();
    }

    private interface Dependency {
        RenderResourceId id();
        boolean isCurrent();
        boolean matches(Object resource);
        long generation();
    }

    private record CapturedDependency<R>(
        GpuResourceReference<R> reference,
        GpuResourceReference.Resolution<R> resolution
    ) implements Dependency {
        private CapturedDependency {
            Objects.requireNonNull(reference, "reference");
            Objects.requireNonNull(resolution, "resolution");
        }

        @Override
        public RenderResourceId id() {
            return resolution.id();
        }

        @Override
        public boolean isCurrent() {
            return reference.isCurrent(resolution);
        }

        @Override
        public boolean matches(Object resource) {
            return resolution.resource() == resource;
        }

        @Override
        public long generation() {
            return resolution.generation();
        }
    }

    /** Builder that captures currently realized dependencies in insertion order. */
    public static final class Builder {
        private final Map<RenderResourceId, Dependency> dependencies = new LinkedHashMap<>();

        private Builder() {}

        /**
         * Captures the reference's current realization.
         *
         * @throws IllegalStateException if the resource is not currently realized
         * @throws IllegalArgumentException if this ID was already captured
         */
        public <R> Builder capture(GpuResourceReference<R> reference) {
            RenderSystem.assertOnRenderThread();
            Objects.requireNonNull(reference, "reference");
            GpuResourceReference.Resolution<R> resolution = reference.requireVersioned();
            Dependency dependency = new CapturedDependency<>(reference, resolution);
            if (dependencies.putIfAbsent(resolution.id(), dependency) != null) {
                throw new IllegalArgumentException("GPU resource was captured more than once: " + resolution.id());
            }
            return this;
        }

        public GpuResourceDependencySnapshot build() {
            return new GpuResourceDependencySnapshot(new ArrayList<>(dependencies.values()));
        }
    }
}
