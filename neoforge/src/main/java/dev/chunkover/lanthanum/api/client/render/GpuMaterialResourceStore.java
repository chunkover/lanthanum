package dev.chunkover.lanthanum.api.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.chunkover.lanthanum.core.render.resource.MaterialDescriptor;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceCatalog;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceDescriptor;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceId;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceStore;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Catalog-backed cache of resolved material bindings. Resolver-owned auxiliary GPU objects remain application-managed. */
public final class GpuMaterialResourceStore implements AutoCloseable {
    private final GpuPipelineResourceStore pipelines;
    private final GpuTextureResourceStore textures;
    private final MaterialResolver resolver;
    private final RenderResourceStore<GpuMaterialResource> resources;

    public GpuMaterialResourceStore(GpuPipelineResourceStore pipelines, GpuTextureResourceStore textures, MaterialResolver resolver) {
        this.pipelines = Objects.requireNonNull(pipelines, "pipelines");
        this.textures = Objects.requireNonNull(textures, "textures");
        this.resolver = Objects.requireNonNull(resolver, "resolver");
        this.resources = new RenderResourceStore<>(this::realize);
    }

    public RenderResourceStore.ReconcileResult reconcile(RenderResourceCatalog.Snapshot snapshot) {
        RenderSystem.assertOnRenderThread();
        Objects.requireNonNull(snapshot, "snapshot");
        List<RenderResourceDescriptor> declarations = snapshot.descriptors().stream().filter(MaterialDescriptor.class::isInstance).toList();
        return resources.reconcile(new RenderResourceCatalog.Snapshot(snapshot.revision(), declarations));
    }

    public Optional<GpuMaterialResource> find(RenderResourceId id) {
        RenderSystem.assertOnRenderThread();
        return resources.find(Objects.requireNonNull(id, "id"));
    }
    public int size() { RenderSystem.assertOnRenderThread(); return resources.size(); }
    public long revision() { RenderSystem.assertOnRenderThread(); return resources.revision(); }
    @Override public void close() { RenderSystem.assertOnRenderThread(); resources.close(); }

    private GpuMaterialResource realize(RenderResourceDescriptor descriptor) throws Exception {
        if (!(descriptor instanceof MaterialDescriptor material)) throw new IllegalArgumentException("Expected MaterialDescriptor: " + descriptor.id());
        GpuPipelineResource pipeline = pipelines.find(material.pipeline()).orElseThrow(() -> new IllegalStateException("Material pipeline has not been realized: " + material.pipeline()));
        return Objects.requireNonNull(resolver.resolve(material, pipeline, textures), "Material resolver returned null for " + material.id());
    }

    @FunctionalInterface public interface MaterialResolver {
        GpuMaterialResource resolve(MaterialDescriptor descriptor, GpuPipelineResource pipeline, GpuTextureResourceStore textures) throws Exception;
    }
}