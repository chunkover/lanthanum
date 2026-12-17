package dev.chunkover.lanthanum.api.client.render;

import com.mojang.blaze3d.systems.RenderSystem;

import dev.chunkover.lanthanum.core.render.resource.BufferDescriptor;
import dev.chunkover.lanthanum.core.render.resource.BufferUpload;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceCatalog;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceDescriptor;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceId;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceStore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** Realizes and retires buffer declarations from immutable catalog snapshots. */
public final class GpuBufferResourceStore implements AutoCloseable {
    private final RenderResourceStore<GpuBufferResource> resources =
        new RenderResourceStore<>(GpuBufferResourceStore::realize);
    private final Map<RenderResourceId, ReplayState> replay = new HashMap<>();

    private static final class ReplayState {
        private final BufferDescriptor descriptor;
        private final List<BufferUpload> uploads = new ArrayList<>();
        private GpuBufferResource replayedResource;
        private ReplayState(BufferDescriptor descriptor) { this.descriptor = descriptor; }
    }

    public RenderResourceStore.ReconcileResult reconcile(RenderResourceCatalog.Snapshot snapshot) {
        RenderSystem.assertOnRenderThread();
        Objects.requireNonNull(snapshot, "snapshot");
        List<RenderResourceDescriptor> buffers = snapshot.descriptors().stream()
            .filter(BufferDescriptor.class::isInstance)
            .toList();
        RenderResourceStore.ReconcileResult result = resources.reconcile(
            new RenderResourceCatalog.Snapshot(snapshot.revision(), buffers)
        );
        replay.entrySet().removeIf(entry -> buffers.stream()
            .filter(BufferDescriptor.class::isInstance)
            .map(BufferDescriptor.class::cast)
            .noneMatch(entry.getValue().descriptor::equals));
        for (Map.Entry<RenderResourceId, ReplayState> entry : replay.entrySet()) {
            ReplayState state = entry.getValue();
            GpuBufferResource current = resources.find(entry.getKey()).orElse(null);
            if (current != null && state.replayedResource != current) {
                // Keep the old marker if an upload fails so the next reconcile retries the full journal.
                for (BufferUpload upload : state.uploads) current.upload(upload);
                state.replayedResource = current;
            }
        }
        return result;
    }

    /**
     * Uploads data and retains an immutable replay copy until the declaration is
     * replaced, explicitly cleared, or the store is closed. Retained uploads are
     * replayed in order whenever this store realizes a new native allocation.
     */
    public void upload(BufferUpload upload) {
        RenderSystem.assertOnRenderThread();
        Objects.requireNonNull(upload, "upload");
        GpuBufferResource resource = resources.find(upload.buffer()).orElseThrow(() ->
            new IllegalArgumentException("No realized buffer for upload target: " + upload.buffer())
        );
        ReplayState state = replay.computeIfAbsent(resource.id(), ignored -> new ReplayState(resource.descriptor()));
        if (!state.descriptor.equals(resource.descriptor())) {
            throw new IllegalStateException("Replay data belongs to a different buffer declaration");
        }
        resource.upload(upload);
        BufferUpload.appendCompacted(state.uploads, upload);
        state.replayedResource = resource;
    }

    /** Stops retaining/replaying CPU upload data for one resource without changing its GPU contents. */
    public void clearReplayData(RenderResourceId id) {
        RenderSystem.assertOnRenderThread();
        replay.remove(Objects.requireNonNull(id, "id"));
    }

    /**
     * Creates a stable logical reference. Resolve it again whenever a resource
     * is needed; do not retain the returned wrapper across reconciliation.
     */
    public GpuResourceReference<GpuBufferResource> reference(RenderResourceId id) {
        Objects.requireNonNull(id, "id");
        return new GpuResourceReference<>(id, () -> findVersioned(id));
    }

    public Optional<GpuBufferResource> find(RenderResourceId id) {
        RenderSystem.assertOnRenderThread();
        return resources.find(Objects.requireNonNull(id, "id"));
    }

    /** Returns the current realization and its store-local generation, if realized. */
    public Optional<GpuResourceReference.Resolution<GpuBufferResource>> findVersioned(RenderResourceId id) {
        RenderSystem.assertOnRenderThread();
        return resources.findVersioned(Objects.requireNonNull(id, "id"))
            .map(realized -> new GpuResourceReference.Resolution<>(realized.id(), realized.generation(), realized.resource()));
    }

    public int size() {
        RenderSystem.assertOnRenderThread(); return resources.size(); }
    public long revision() {
        RenderSystem.assertOnRenderThread(); return resources.revision(); }

    /** Abandons handles after their owning GPU device has already been destroyed. */
    public void abandonAfterDeviceLoss() {
        RenderSystem.assertOnRenderThread();
        resources.abandonAll();
    }

    @Override
    public void close() {
        RenderSystem.assertOnRenderThread();
        resources.close();
        replay.clear();
    }

    private static GpuBufferResource realize(RenderResourceDescriptor descriptor) {
        if (!(descriptor instanceof BufferDescriptor buffer)) {
            throw new IllegalArgumentException(
                "GpuBufferResourceStore only realizes BufferDescriptor: " + descriptor.id()
            );
        }
        return GpuBufferResource.create(buffer);
    }
}
