package dev.chunkover.lanthanum.api.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.GpuDevice;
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
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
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
    private GpuDevice realizedDevice;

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
        ensureDevice();
        List<RenderResourceId> invalidated = new java.util.ArrayList<>(affectedDependents(snapshot));
        Map<RenderResourceId, Long> previousPipelineGenerations = pipelineGenerations(lastSnapshot);
        RenderResourceStore.ReconcileResult bufferResult = buffers.reconcile(snapshot);
        boolean reconcilingMaterials = false;
        try {
            RenderResourceStore.ReconcileResult textureResult = textures.reconcile(snapshot);
            RenderResourceStore.ReconcileResult pipelineResult = pipelines.reconcile(snapshot);
            invalidated.addAll(changedPipelineDependents(snapshot, previousPipelineGenerations));
            invalidated = List.copyOf(new LinkedHashSet<>(invalidated));
            RenderResourceStore.ReconcileResult materialResult = null;
            if (materials != null) {
                reconcilingMaterials = true;
                materialResult = materials.reconcile(snapshot, invalidated);
            }
            lastSnapshot = snapshot;
            return new ReconcileResult(bufferResult, textureResult, pipelineResult, materialResult, invalidated);
        } catch (RuntimeException | Error failure) {
            if (reconcilingMaterials && failure instanceof RenderResourceStore.ResourceRetirementException) {
                // RenderResourceStore commits its new map before reporting retirement failures.
                // Keep the newly committed material wrappers alive and advance the snapshot.
                lastSnapshot = snapshot;
            } else {
                invalidateMaterialsAfterFailure(snapshot, failure);
            }
            throw failure;
        }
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
        ensureDevice();
        List<RenderResourceId> invalidated = new java.util.ArrayList<>(affectedDependents(snapshot));
        Map<RenderResourceId, Long> previousPipelineGenerations = pipelineGenerations(lastSnapshot);
        RenderResourceStore.ReconcileResult bufferResult = buffers.reconcile(snapshot);
        boolean reconcilingMaterials = false;
        try {
            RenderResourceStore.ReconcileResult textureResult = textures.reconcile(snapshot);
            RenderResourceStore.ReconcileResult pipelineResult = pipelines.reconcile(snapshot, resourceManager);
            invalidated.addAll(changedPipelineDependents(snapshot, previousPipelineGenerations));
            invalidated = List.copyOf(new java.util.LinkedHashSet<>(invalidated));
            RenderResourceStore.ReconcileResult materialResult = null;
            if (materials != null) {
                reconcilingMaterials = true;
                materialResult = materials.reconcile(snapshot, invalidated);
            }
            lastSnapshot = snapshot;
            return new ReconcileResult(bufferResult, textureResult, pipelineResult, materialResult, invalidated);
        } catch (IOException | RuntimeException | Error failure) {
            if (reconcilingMaterials && failure instanceof RenderResourceStore.ResourceRetirementException) {
                // RenderResourceStore commits its new map before reporting retirement failures.
                // Keep the newly committed material wrappers alive and advance the snapshot.
                lastSnapshot = snapshot;
            } else {
                invalidateMaterialsAfterFailure(snapshot, failure);
            }
            throw failure;
        }
    }

    /**
     * Rebuilds all realized resources after Minecraft has replaced a lost GPU device.
     * Call only after the old device has been destroyed and RenderSystem exposes its replacement.
     */
    public ReconcileResult recreateAfterDeviceLoss(RenderResourceCatalog.Snapshot snapshot) {
        ensureUsable();
        validate(snapshot);
        GpuDevice replacement = RenderSystem.getDevice();
        if (realizedDevice == null || replacement == realizedDevice) {
            throw new IllegalStateException("A different GPU device must be active before recovery");
        }
        abandonRealizations();
        realizedDevice = replacement;
        lastSnapshot = new RenderResourceCatalog.Snapshot(List.of());
        return reconcile(snapshot);
    }

    /** Source-aware recovery variant for resource-pack shader resolution. */
    public ReconcileResult recreateAfterDeviceLoss(
        RenderResourceCatalog.Snapshot snapshot, ResourceManager resourceManager
    ) throws IOException {
        ensureUsable();
        validate(snapshot);
        Objects.requireNonNull(resourceManager, "resourceManager");
        GpuDevice replacement = RenderSystem.getDevice();
        if (realizedDevice == null || replacement == realizedDevice) {
            throw new IllegalStateException("A different GPU device must be active before recovery");
        }
        abandonRealizations();
        realizedDevice = replacement;
        lastSnapshot = new RenderResourceCatalog.Snapshot(List.of());
        return reconcile(snapshot, resourceManager);
    }

    private void invalidateMaterialsAfterFailure(RenderResourceCatalog.Snapshot snapshot, Throwable failure) {
        if (materials == null) return;
        try {
            materials.invalidateAll(snapshot, lastSnapshot);
        } catch (RuntimeException | Error invalidationFailure) {
            failure.addSuppressed(invalidationFailure);
        }
    }

    private void abandonRealizations() {
        if (realizedDevice == null) {
            throw new IllegalStateException("Cannot abandon GPU resources before a device was realized");
        }
        GpuResourceRetirementQueue.abandonAfterDeviceLoss(realizedDevice);
        if (materials != null) materials.abandonAfterDeviceLoss();
        pipelines.abandonAfterDeviceLoss();
        textures.abandonAfterDeviceLoss();
        buffers.abandonAfterDeviceLoss();
    }

    private void ensureDevice() {
        GpuDevice current = RenderSystem.getDevice();
        if (realizedDevice == null) realizedDevice = current;
        else if (realizedDevice != current) {
            throw new IllegalStateException(
                "GPU device changed; call recreateAfterDeviceLoss with the current catalog before rendering"
            );
        }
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

    /**
     * Finds material consumers of pipelines whose realized native handle changed.
     * This also catches source-aware shader reloads where catalog declarations
     * are unchanged, without invalidating unrelated materials.
     */
    private List<RenderResourceId> changedPipelineDependents(
        RenderResourceCatalog.Snapshot snapshot,
        Map<RenderResourceId, Long> previousPipelineGenerations
    ) {
        var previousGraph = RenderResourceDependencyGraph.from(lastSnapshot);
        var currentGraph = RenderResourceDependencyGraph.from(snapshot);
        LinkedHashSet<RenderResourceId> affected = new LinkedHashSet<>();
        for (var descriptor : snapshot.descriptors()) {
            if (!(descriptor instanceof dev.chunkover.lanthanum.core.render.resource.RenderPipelineDescriptor)) continue;
            RenderResourceId id = descriptor.id();
            Long previousGeneration = previousPipelineGenerations.get(id);
            Long currentGeneration = pipelines.findVersioned(id)
                .map(GpuResourceReference.Resolution::generation)
                .orElse(null);
            if (!Objects.equals(previousGeneration, currentGeneration)) {
                affected.addAll(previousGraph.dependentsOf(id));
                affected.addAll(currentGraph.dependentsOf(id));
            }
        }
        return List.copyOf(affected);
    }

    private Map<RenderResourceId, Long> pipelineGenerations(RenderResourceCatalog.Snapshot snapshot) {
        Map<RenderResourceId, Long> result = new LinkedHashMap<>();
        for (var descriptor : snapshot.descriptors()) {
            if (descriptor instanceof dev.chunkover.lanthanum.core.render.resource.RenderPipelineDescriptor) {
                pipelines.findVersioned(descriptor.id()).ifPresent(
                    realized -> result.put(descriptor.id(), realized.generation()));
            }
        }
        return result;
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
