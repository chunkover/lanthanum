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
        private ReplayState(BufferDescriptor descriptor) { this.descriptor = descriptor; }
    }

    public RenderResourceStore.ReconcileResult reconcile(RenderResourceCatalog.Snapshot snapshot) {
        RenderSystem.assertOnRenderThread();
        Objects.requireNonNull(snapshot, "snapshot");
        Map<RenderResourceId, GpuBufferResource> previous = new HashMap<>();
        replay.keySet().forEach(id -> resources.find(id).ifPresent(value -> previous.put(id, value)));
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
            GpuBufferResource current = resources.find(entry.getKey()).orElse(null);
            if (current != null && previous.get(entry.getKey()) != current) {
                for (BufferUpload upload : entry.getValue().uploads) current.upload(upload);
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
        appendCompacted(state.uploads, upload);
    }

    /** Merges overlapping/adjacent byte ranges so repeated dynamic writes do not grow the journal indefinitely. */
    private static void appendCompacted(List<BufferUpload> journal, BufferUpload next) {
        long start = next.offsetBytes();
        long end = Math.addExact(start, next.sizeBytes());
        List<BufferUpload> merged = new ArrayList<>();
        boolean expanded;
        do {
            expanded = false;
            for (BufferUpload existing : journal) {
                if (merged.contains(existing)) continue;
                long existingStart = existing.offsetBytes();
                long existingEnd = Math.addExact(existingStart, existing.sizeBytes());
                if (existingStart <= end && existingEnd >= start) {
                    merged.add(existing);
                    long newStart = Math.min(start, existingStart);
                    long newEnd = Math.max(end, existingEnd);
                    if (newStart != start || newEnd != end) expanded = true;
                    start = newStart;
                    end = newEnd;
                }
            }
        } while (expanded);

        if (merged.isEmpty()) {
            journal.add(next);
            return;
        }
        int length = Math.toIntExact(end - start);
        byte[] bytes = new byte[length];
        for (BufferUpload existing : journal) {
            if (merged.contains(existing)) copy(existing, start, bytes);
        }
        copy(next, start, bytes);
        journal.removeAll(merged);
        journal.add(new BufferUpload(next.buffer(), start, ByteBuffer.wrap(bytes)));
    }

    private static void copy(BufferUpload upload, long baseOffset, byte[] target) {
        ByteBuffer source = upload.data();
        int destination = Math.toIntExact(upload.offsetBytes() - baseOffset);
        source.get(target, destination, source.remaining());
    }

    /** Stops retaining/replaying CPU upload data for one resource without changing its GPU contents. */
    public void clearReplayData(RenderResourceId id) {
        RenderSystem.assertOnRenderThread();
        replay.remove(Objects.requireNonNull(id, "id"));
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
