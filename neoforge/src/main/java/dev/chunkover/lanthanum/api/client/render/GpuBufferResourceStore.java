package dev.chunkover.lanthanum.api.client.render;

import com.mojang.blaze3d.systems.RenderSystem;

import dev.chunkover.lanthanum.core.render.resource.BufferDescriptor;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceCatalog;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceDescriptor;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceId;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceStore;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Realizes and retires buffer declarations from immutable catalog snapshots. */
public final class GpuBufferResourceStore implements AutoCloseable {
    private final RenderResourceStore<GpuBufferResource> resources =
        new RenderResourceStore<>(GpuBufferResourceStore::realize);

    public RenderResourceStore.ReconcileResult reconcile(RenderResourceCatalog.Snapshot snapshot) {
        RenderSystem.assertOnRenderThread();
        Objects.requireNonNull(snapshot, "snapshot");
        List<RenderResourceDescriptor> buffers = snapshot.descriptors().stream()
            .filter(BufferDescriptor.class::isInstance)
            .toList();
        return resources.reconcile(new RenderResourceCatalog.Snapshot(snapshot.revision(), buffers));
    }

    public Optional<GpuBufferResource> find(RenderResourceId id) {
        RenderSystem.assertOnRenderThread();
        return resources.find(Objects.requireNonNull(id, "id"));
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
