package dev.chunkover.lanthanum.api.client.render;

import com.mojang.blaze3d.systems.RenderSystem;

import dev.chunkover.lanthanum.core.render.resource.RenderResourceCatalog;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceDescriptor;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceId;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceStore;
import dev.chunkover.lanthanum.core.render.resource.TextureDescriptor;
import dev.chunkover.lanthanum.core.render.resource.TextureUpload;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Loader-owned realization store for texture declarations in a resource catalog.
 *
 * <p>Non-texture declarations are intentionally left to their own backend
 * realizers. This adapter filters a stable catalog snapshot without changing
 * its revision, then delegates transactional replacement and retirement to
 * {@link RenderResourceStore}. All operations that allocate or retire native
 * textures must run on Minecraft's render thread.</p>
 */
public final class GpuTextureResourceStore implements AutoCloseable {
    private final RenderResourceStore<GpuTextureResource> resources =
        new RenderResourceStore<>(GpuTextureResourceStore::realize);
    private final Map<RenderResourceId, ReplayState> replay = new HashMap<>();

    private static final class ReplayState {
        private final TextureDescriptor descriptor;
        private final List<TextureUpload> uploads = new ArrayList<>();
        private GpuTextureResource replayedResource;
        private ReplayState(TextureDescriptor descriptor) { this.descriptor = descriptor; }
    }

    /**
     * Reconciles only {@link TextureDescriptor} entries from the supplied
     * catalog snapshot. Shader, pipeline, and material descriptors are ignored.
     */
    public RenderResourceStore.ReconcileResult reconcile(RenderResourceCatalog.Snapshot snapshot) {
        RenderSystem.assertOnRenderThread();
        Objects.requireNonNull(snapshot, "snapshot");
        List<RenderResourceDescriptor> textures = snapshot.descriptors().stream()
            .filter(TextureDescriptor.class::isInstance)
            .toList();
        RenderResourceStore.ReconcileResult result = resources.reconcile(
            new RenderResourceCatalog.Snapshot(snapshot.revision(), textures)
        );
        replay.entrySet().removeIf(entry -> textures.stream()
            .filter(TextureDescriptor.class::isInstance)
            .map(TextureDescriptor.class::cast)
            .noneMatch(entry.getValue().descriptor::equals));
        for (Map.Entry<RenderResourceId, ReplayState> entry : replay.entrySet()) {
            ReplayState state = entry.getValue();
            GpuTextureResource current = resources.find(entry.getKey()).orElse(null);
            if (current != null && state.replayedResource != current) {
                // Keep the old marker if an upload fails so the next reconcile retries the full journal.
                for (TextureUpload upload : state.uploads) current.upload(upload);
                state.replayedResource = current;
            }
        }
        return result;
    }

    /** Returns the realized texture for an ID, if the current snapshot contains it. */
    /**
     * Uploads data and retains an immutable replay copy until the declaration is
     * replaced, explicitly cleared, or the store is closed. Retained uploads are
     * replayed in order whenever this store realizes a new native allocation.
     */
    public void upload(TextureUpload upload) {
        RenderSystem.assertOnRenderThread();
        Objects.requireNonNull(upload, "upload");
        GpuTextureResource resource = resources.find(upload.texture()).orElseThrow(() ->
            new IllegalArgumentException("No realized texture for upload target: " + upload.texture())
        );
        ReplayState state = replay.computeIfAbsent(resource.id(), ignored -> new ReplayState(resource.descriptor()));
        if (!state.descriptor.equals(resource.descriptor())) {
            throw new IllegalStateException("Replay data belongs to a different texture declaration");
        }
        resource.upload(upload);
        TextureUpload.appendCompacted(state.uploads, upload);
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
    public GpuResourceReference<GpuTextureResource> reference(RenderResourceId id) {
        Objects.requireNonNull(id, "id");
        return new GpuResourceReference<>(id, () -> findVersioned(id));
    }

    public Optional<GpuTextureResource> find(RenderResourceId id) {
        RenderSystem.assertOnRenderThread();
        return resources.find(Objects.requireNonNull(id, "id"));
    }

    /** Returns the current realization and its store-local generation, if realized. */
    public Optional<GpuResourceReference.Resolution<GpuTextureResource>> findVersioned(RenderResourceId id) {
        RenderSystem.assertOnRenderThread();
        return resources.findVersioned(Objects.requireNonNull(id, "id"))
            .map(realized -> new GpuResourceReference.Resolution<>(realized.id(), realized.generation(), realized.resource()));
    }

    public int size() {
        RenderSystem.assertOnRenderThread();
        return resources.size();
    }

    /** Revision of the last successfully reconciled texture snapshot. */
    public long revision() {
        RenderSystem.assertOnRenderThread();
        return resources.revision();
    }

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

    private static GpuTextureResource realize(RenderResourceDescriptor descriptor) {
        if (!(descriptor instanceof TextureDescriptor texture)) {
            throw new IllegalArgumentException(
                "GpuTextureResourceStore only realizes TextureDescriptor: " + descriptor.id()
            );
        }
        return GpuTextureResource.create(texture);
    }
}
