package dev.chunkover.lanthanum.api.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceCatalog;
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
    private boolean closed;

    public GpuRenderResourceSet(
        GpuBufferResourceStore buffers,
        GpuTextureResourceStore textures,
        GpuPipelineResourceStore pipelines
    ) {
        this.buffers = Objects.requireNonNull(buffers, "buffers");
        this.textures = Objects.requireNonNull(textures, "textures");
        this.pipelines = Objects.requireNonNull(pipelines, "pipelines");
    }

    /**
     * Validates the full catalog, then reconciles each typed store in dependency order.
     * Use this overload when the pipeline resolver owns shader loading.
     */
    public ReconcileResult reconcile(RenderResourceCatalog.Snapshot snapshot) {
        ensureUsable();
        validate(snapshot);
        RenderResourceStore.ReconcileResult bufferResult = buffers.reconcile(snapshot);
        RenderResourceStore.ReconcileResult textureResult = textures.reconcile(snapshot);
        RenderResourceStore.ReconcileResult pipelineResult = pipelines.reconcile(snapshot);
        return new ReconcileResult(bufferResult, textureResult, pipelineResult);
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
        RenderResourceStore.ReconcileResult bufferResult = buffers.reconcile(snapshot);
        RenderResourceStore.ReconcileResult textureResult = textures.reconcile(snapshot);
        RenderResourceStore.ReconcileResult pipelineResult = pipelines.reconcile(snapshot, resourceManager);
        return new ReconcileResult(bufferResult, textureResult, pipelineResult);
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

    @Override
    public void close() {
        RenderSystem.assertOnRenderThread();
        if (closed) return;
        closed = true;
        RuntimeException failure = null;
        failure = closeCollecting(pipelines, failure);
        failure = closeCollecting(textures, failure);
        failure = closeCollecting(buffers, failure);
        if (failure != null) throw failure;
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
        RenderResourceStore.ReconcileResult pipelines
    ) {
        public ReconcileResult {
            Objects.requireNonNull(buffers, "buffers");
            Objects.requireNonNull(textures, "textures");
            Objects.requireNonNull(pipelines, "pipelines");
        }

        public boolean changed() {
            return buffers.changed() || textures.changed() || pipelines.changed();
        }
    }
}
