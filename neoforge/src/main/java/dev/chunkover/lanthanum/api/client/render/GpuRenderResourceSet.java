package dev.chunkover.lanthanum.api.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceCatalog;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceDelta;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceDependencyGraph;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceId;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceStore;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceValidationIssue;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceValidator;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.util.List;
import java.util.Objects;

/**
 * Coordinates the typed GPU stores that realize one immutable resource-catalog snapshot.
 *
 * <p>The set owns the supplied stores and closes them in reverse dependency order.
 * Reconciliation validates the complete catalog first, then updates buffers,
 * textures, and pipelines. Each underlying store is transactional by itself;
 * this coordinator deliberately does not claim an all-or-nothing transaction
 * across independent native resource domains.</p>
 *
 * <p>All operations that access stores or allocate/retire GPU objects must run
 * on Minecraft's render thread. Resource handles returned by the accessors are
 * borrowed and remain subject to replacement/retirement by the next reconcile.</p>
 */
public final class GpuRenderResourceSet implements AutoCloseable {
    private final GpuBufferResourceStore buffers;
    private final GpuTextureResourceStore textures;
    private final GpuPipelineResourceStore pipelines;
    private final GpuMaterialResourceStore materials;
    private RenderResourceCatalog.Snapshot lastSnapshot = new RenderResourceCatalog.Snapshot(List.of());
    private boolean closed;

    public GpuRenderResourceSet(
        GpuBufferResourceStore buffers,
        GpuTextureResourceStore textures,
        GpuPipelineResourceStore pipelines
    ) {
        this(buffers, textures, pipelines, null);
    }

    public GpuRenderResourceSet(GpuBufferResourceStore buffers, GpuTextureResourceStore textures,
                                GpuPipelineResourceStore pipelines, GpuMaterialResourceStore materials) {
        this.buffers = Objects.requireNonNull(buffers, "buffers");
        this.textures = Objects.requireNonNull(textures, "textures");
        this.pipelines = Objects.requireNonNull(pipelines, "pipelines");
        if (materials != null && !materials.uses(pipelines, textures)) {
            throw new IllegalArgumentException(
                "Material store must use the same pipeline and texture stores as this resource set"
            );
        }
        this.materials = materials;
    }

    /**
     * Validates the full catalog, then reconciles each typed store in dependency order.
     * Use this overload when the pipeline resolver owns shader loading.
     */
    public ReconcileResult reconcile(RenderResourceCatalog.Snapshot snapshot) {
        ensureUsable();
        validate(snapshot);
        List<RenderResourceId> invalidated = new java.util.ArrayList<>(affectedDependents(snapshot));
        RenderResourceStore.ReconcileResult bufferResult = buffers.reconcile(snapshot);
        RenderResourceStore.ReconcileResult textureResult = textures.reconcile(snapshot);
        RenderResourceStore.ReconcileResult pipelineResult = pipelines.reconcile(snapshot);
        if (materials != null && (pipelineResult.changed() || textureResult.changed())) {
            snapshot.descriptors().stream().filter(dev.chunkover.lanthanum.core.render.resource.MaterialDescriptor.class::isInstance)
                .map(dev.chunkover.lanthanum.core.render.resource.RenderResourceDescriptor::id)
                .forEach(invalidated::add);
        }
        invalidated = List.copyOf(new java.util.LinkedHashSet<>(invalidated));
        RenderResourceStore.ReconcileResult materialResult = materials == null ? null : materials.reconcile(snapshot, invalidated);
        lastSnapshot = snapshot;
        return new ReconcileResult(bufferResult, textureResult, pipelineResult, materialResult, invalidated);
    }

    /**
     * Source-aware pipeline variant. Shader resources are resolved against the
     * supplied active resource-pack manager before pipeline realization.
     */
    public ReconcileResult reconcile(
        RenderResourceCatalog.Snapshot snapshot,
        ResourceManager resourceManager
    ) throws IOException {
        ensureUsable();
        validate(snapshot);
        Objects.requireNonNull(resourceManager, "resourceManager");
        List<RenderResourceId> invalidated = new java.util.ArrayList<>(affectedDependents(snapshot));
        RenderResourceStore.ReconcileResult bufferResult = buffers.reconcile(snapshot);
        RenderResourceStore.ReconcileResult textureResult = textures.reconcile(snapshot);
        RenderResourceStore.ReconcileResult pipelineResult = pipelines.reconcile(snapshot, resourceManager);
        if (materials != null && (pipelineResult.changed() || textureResult.changed())) {
            snapshot.descriptors().stream()
                .filter(dev.chunkover.lanthanum.core.render.resource.MaterialDescriptor.class::isInstance)
                .map(dev.chunkover.lanthanum.core.render.resource.RenderResourceDescriptor::id)
                .forEach(invalidated::add);
        }
        invalidated = List.copyOf(new java.util.LinkedHashSet<>(invalidated));
        RenderResourceStore.ReconcileResult materialResult = materials == null ? null : materials.reconcile(snapshot, invalidated);
        lastSnapshot = snapshot;
        return new ReconcileResult(bufferResult, textureResult, pipelineResult, materialResult, invalidated);
    }

    public GpuBufferResourceStore buffers() {
        ensureUsable();
        return buffers;
    }

    public GpuTextureResourceStore textures() {
        ensureUsable();
        return textures;
    }

    public GpuPipelineResourceStore pipelines() {
        ensureUsable();
        return pipelines;
    }

    public GpuMaterialResourceStore materials() {
        ensureUsable();
        if (materials == null) throw new IllegalStateException("No GpuMaterialResourceStore was configured");
        return materials;
    }

    @Override
    public void close() {
        RenderSystem.assertOnRenderThread();
        if (closed) return;
        closed = true;
        RuntimeException failure = null;
        if (materials != null) failure = closeCollecting(materials, failure);
        failure = closeCollecting(pipelines, failure);
        failure = closeCollecting(textures, failure);
        failure = closeCollecting(buffers, failure);
        if (failure != null) throw failure;
    }

    private List<RenderResourceId> affectedDependents(RenderResourceCatalog.Snapshot snapshot) {
        RenderResourceDelta delta = RenderResourceDelta.between(lastSnapshot, snapshot);
        var previous = RenderResourceDependencyGraph.from(lastSnapshot).affectedDependents(delta);
        var current = RenderResourceDependencyGraph.from(snapshot).affectedDependents(delta);
        java.util.LinkedHashSet<RenderResourceId> result = new java.util.LinkedHashSet<>(previous);
        result.addAll(current);
        return List.copyOf(result);
    }

    private static void validate(RenderResourceCatalog.Snapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        List<RenderResourceValidationIssue> issues = RenderResourceValidator.validate(snapshot);
        if (!issues.isEmpty()) {
            throw new IllegalArgumentException("Invalid render resource catalog: "
                + issues.stream()
                    .map(issue -> issue.code() + ": " + issue.message())
                    .toList());
        }
    }

    private static RuntimeException closeCollecting(AutoCloseable resource, RuntimeException previous) {
        try {
            resource.close();
        } catch (Exception exception) {
            if (previous == null) {
                return new IllegalStateException("Failed to close GPU resource store", exception);
            }
            previous.addSuppressed(exception);
        }
        return previous;
    }

    private void ensureUsable() {
        RenderSystem.assertOnRenderThread();
        if (closed) throw new IllegalStateException("GPU render resource set is closed");
    }

    public record ReconcileResult(
        RenderResourceStore.ReconcileResult buffers,
        RenderResourceStore.ReconcileResult textures,
        RenderResourceStore.ReconcileResult pipelines,
        RenderResourceStore.ReconcileResult materials,
        List<RenderResourceId> invalidatedDependents
    ) {
        public ReconcileResult {
            Objects.requireNonNull(buffers, "buffers");
            Objects.requireNonNull(textures, "textures");
            Objects.requireNonNull(pipelines, "pipelines");
            invalidatedDependents = List.copyOf(Objects.requireNonNull(invalidatedDependents, "invalidatedDependents"));
        }

        public boolean changed() {
            return buffers.changed() || textures.changed() || pipelines.changed() || (materials != null && materials.changed()) || !invalidatedDependents.isEmpty();
        }
    }
}
