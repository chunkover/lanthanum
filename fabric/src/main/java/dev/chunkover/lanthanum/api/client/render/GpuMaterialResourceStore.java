package dev.chunkover.lanthanum.api.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.chunkover.lanthanum.core.render.resource.MaterialDescriptor;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceCatalog;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceDescriptor;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceId;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceStore;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Objects;
import java.util.Optional;

/** Catalog-backed cache of resolved material bindings. Resolver-owned auxiliary GPU objects remain application-managed. */
public final class GpuMaterialResourceStore implements AutoCloseable {
    private final GpuPipelineResourceStore pipelines;
    private final GpuTextureResourceStore textures;
    private final MaterialResolver resolver;
    private final RenderResourceStore<GpuMaterialResource> resources;
    private final Map<RenderResourceId, Long> invalidationGenerations = new HashMap<>();

    public GpuMaterialResourceStore(GpuPipelineResourceStore pipelines, GpuTextureResourceStore textures, MaterialResolver resolver) {
        this.pipelines = Objects.requireNonNull(pipelines, "pipelines");
        this.textures = Objects.requireNonNull(textures, "textures");
        this.resolver = Objects.requireNonNull(resolver, "resolver");
        this.resources = new RenderResourceStore<>(this::realize);
    }

    public RenderResourceStore.ReconcileResult reconcile(RenderResourceCatalog.Snapshot snapshot) {
        return reconcile(snapshot, List.of());
    }

    /** Forces bindings that depend on changed pipeline/texture declarations to be resolved again. */
    public RenderResourceStore.ReconcileResult reconcile(RenderResourceCatalog.Snapshot snapshot,
                                                           List<RenderResourceId> invalidatedDependents) {
        RenderSystem.assertOnRenderThread();
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(invalidatedDependents, "invalidatedDependents");
        for (RenderResourceId id : invalidatedDependents) {
            if (snapshot.find(id).filter(MaterialDescriptor.class::isInstance).isPresent()) {
                invalidationGenerations.merge(id, 1L, Long::sum);
            }
        }
        List<RenderResourceDescriptor> declarations = snapshot.descriptors().stream()
            .filter(MaterialDescriptor.class::isInstance)
            .map(MaterialDescriptor.class::cast)
            .<RenderResourceDescriptor>map(material -> new MaterialRealizationDescriptor(
                material, invalidationGenerations.getOrDefault(material.id(), 0L)))
            .toList();
        RenderResourceStore.ReconcileResult result =
            resources.reconcile(new RenderResourceCatalog.Snapshot(snapshot.revision(), declarations));
        java.util.Set<RenderResourceId> liveIds = declarations.stream()
            .map(RenderResourceDescriptor::id)
            .collect(java.util.stream.Collectors.toSet());
        invalidationGenerations.keySet().retainAll(liveIds);
        return result;
    }

    /**
     * Invalidates cached bindings after a coordinated dependency update fails.
     * Includes declarations from the previous snapshot so removed materials are invalidated too.
     */
    public void invalidateAll(RenderResourceCatalog.Snapshot snapshot,
                              RenderResourceCatalog.Snapshot previousSnapshot) {
        RenderSystem.assertOnRenderThread();
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(previousSnapshot, "previousSnapshot");
        java.util.LinkedHashSet<RenderResourceId> ids = new java.util.LinkedHashSet<>();
        for (RenderResourceCatalog.Snapshot candidate : List.of(snapshot, previousSnapshot)) {
            for (RenderResourceDescriptor descriptor : candidate.descriptors()) {
                if (descriptor instanceof MaterialDescriptor material) ids.add(material.id());
            }
        }
        for (RenderResourceId id : ids) {
            if (snapshot.find(id).filter(MaterialDescriptor.class::isInstance).isPresent()) {
                invalidationGenerations.merge(id, 1L, Long::sum);
            }
            resources.find(id).ifPresent(GpuMaterialResource::close);
        }
    }

    /** Invalidates cached bindings without retiring allocations from a lost device. */
    public void abandonAfterDeviceLoss() {
        RenderSystem.assertOnRenderThread();
        for (GpuMaterialResource resource : resources.abandonAll()) resource.close();
        invalidationGenerations.clear();
    }

    boolean uses(GpuPipelineResourceStore pipelineStore, GpuTextureResourceStore textureStore) {
        return pipelines == pipelineStore && textures == textureStore;
    }

    /**
     * Creates a stable logical reference that resolves the current realization
     * on demand. The returned resource wrapper remains borrowed.
     */
    public GpuResourceReference<GpuMaterialResource> reference(RenderResourceId id) {
        Objects.requireNonNull(id, "id");
        return new GpuResourceReference<>(id, () -> findVersioned(id));
    }

    public Optional<GpuMaterialResource> find(RenderResourceId id) {
        RenderSystem.assertOnRenderThread();
        return resources.find(Objects.requireNonNull(id, "id"))
            .filter(GpuMaterialResource::isOpen);
    }

    /** Returns the current realization and its store-local generation, if realized. */
    public Optional<GpuResourceReference.Resolution<GpuMaterialResource>> findVersioned(RenderResourceId id) {
        RenderSystem.assertOnRenderThread();
        return resources.findVersioned(Objects.requireNonNull(id, "id"))
            .filter(realized -> realized.resource().isOpen())
            .map(realized -> new GpuResourceReference.Resolution<>(realized.id(), realized.generation(), realized.resource()));
    }
    public int size() { RenderSystem.assertOnRenderThread(); return resources.size(); }
    public long revision() { RenderSystem.assertOnRenderThread(); return resources.revision(); }
    @Override public void close() { RenderSystem.assertOnRenderThread(); resources.close(); }

    private GpuMaterialResource realize(RenderResourceDescriptor descriptor) throws Exception {
        if (!(descriptor instanceof MaterialRealizationDescriptor realization)) throw new IllegalArgumentException("Expected material realization descriptor: " + descriptor.id());
        MaterialDescriptor material = realization.material();
        GpuPipelineResource pipeline = pipelines.find(material.pipeline()).orElseThrow(() -> new IllegalStateException("Material pipeline has not been realized: " + material.pipeline()));
        GpuMaterialResource resolved = Objects.requireNonNull(
            resolver.resolve(material, pipeline, textures), "Material resolver returned null for " + material.id());
        if (!material.id().equals(resolved.id())) {
            try { resolved.close(); } catch (Exception closeFailure) {
                throw new IllegalStateException("Resolved material has a mismatched ID and could not be closed", closeFailure);
            }
            throw new IllegalStateException("Material resolver returned " + resolved.id() + " for " + material.id());
        }
        return resolved;
    }

    private record MaterialRealizationDescriptor(MaterialDescriptor material, long generation)
        implements RenderResourceDescriptor {
        private MaterialRealizationDescriptor {
            Objects.requireNonNull(material, "material");
            if (generation < 0) throw new IllegalArgumentException("generation must not be negative");
        }
        @Override public RenderResourceId id() { return material.id(); }
    }

    @FunctionalInterface public interface MaterialResolver {
        GpuMaterialResource resolve(MaterialDescriptor descriptor, GpuPipelineResource pipeline, GpuTextureResourceStore textures) throws Exception;
    }
}