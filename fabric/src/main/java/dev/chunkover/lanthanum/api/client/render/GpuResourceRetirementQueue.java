package dev.chunkover.lanthanum.api.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.GpuFence;
import com.mojang.renderpearl.api.device.GpuDevice;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Render-thread-only retirement queue for GPU objects referenced by submitted
 * Minecraft frame commands.
 *
 * <p>Retirement requests are queued immediately, then sealed together at the
 * next frame-extraction collection boundary. One fence covers every resource
 * retired for the same device at that boundary, avoiding redundant completion
 * markers while preserving the submission lifetime of every allocation.</p>
 */
final class GpuResourceRetirementQueue {
    private static final ArrayDeque<PendingRetirement> UNSEALED = new ArrayDeque<>();
    private static final ArrayDeque<RetirementBatch> SEALED = new ArrayDeque<>();

    private GpuResourceRetirementQueue() {
    }

    static void retire(GpuDevice ownerDevice, AutoCloseable resource) {
        RenderSystem.assertOnRenderThread();
        Objects.requireNonNull(ownerDevice, "ownerDevice");
        Objects.requireNonNull(resource, "resource");

        if (RenderSystem.getDevice() != ownerDevice) {
            throw new IllegalStateException(
                "Cannot retire a GPU resource through a different device"
            );
        }
        UNSEALED.addLast(new PendingRetirement(ownerDevice, resource));
    }

    static void collect() {
        RenderSystem.assertOnRenderThread();
        sealPendingRetirements();
        RuntimeException failure = null;

        while (!SEALED.isEmpty()) {
            RetirementBatch batch = SEALED.peekFirst();
            ensureCurrentDevice(batch.device());
            if (!batch.fence().awaitCompletion(0L)) break;

            SEALED.removeFirst();
            failure = closeBatch(batch, failure, "Failed to retire GPU resources");
        }

        if (failure != null) throw failure;
    }

    /**
     * Performs a non-blocking final retirement pass before Minecraft destroys
     * the GPU device. Only already-sealed batches with signaled fences are
     * released. Unsealed resources and incomplete batches are left to device
     * teardown; shutdown never creates fences or waits for GPU completion.
     */
    static int shutdown() {
        RenderSystem.assertOnRenderThread();
        RuntimeException failure = null;
        int abandoned = UNSEALED.size();

        UNSEALED.clear();
        while (!SEALED.isEmpty()) {
            RetirementBatch batch = SEALED.removeFirst();
            try {
                ensureCurrentDevice(batch.device());
                if (!batch.fence().awaitCompletion(0L)) {
                    abandoned += batch.resources().size();
                    continue;
                }
                failure = closeBatch(
                    batch,
                    failure,
                    "Failed to release completed GPU resources during shutdown"
                );
            } catch (RuntimeException exception) {
                abandoned += batch.resources().size();
                failure = appendFailure(
                    failure,
                    "Could not safely finalize GPU resources during shutdown",
                    exception
                );
            }
        }

        if (failure != null) throw failure;
        return abandoned;
    }

    /**
     * Drops bookkeeping for a device that has already been destroyed. Neither
     * its fences nor its resources may be closed through the replacement device.
     */
    static int abandonAfterDeviceLoss(GpuDevice lostDevice) {
        RenderSystem.assertOnRenderThread();
        Objects.requireNonNull(lostDevice, "lostDevice");
        if (RenderSystem.getDevice() == lostDevice) {
            throw new IllegalStateException(
                "Cannot abandon GPU retirements while the lost device is still active"
            );
        }

        int abandoned = 0;
        var unsealedIterator = UNSEALED.iterator();
        while (unsealedIterator.hasNext()) {
            if (unsealedIterator.next().device() == lostDevice) {
                unsealedIterator.remove();
                abandoned++;
            }
        }

        var sealedIterator = SEALED.iterator();
        while (sealedIterator.hasNext()) {
            RetirementBatch batch = sealedIterator.next();
            if (batch.device() == lostDevice) {
                sealedIterator.remove();
                abandoned += batch.resources().size();
            }
        }
        return abandoned;
    }

    /**
     * Creates one completion marker for each contiguous group of resources
     * owned by the same device. Fence creation occurs only at the collection
     * boundary, after callers have closed their active RenderPass.
     */
    private static void sealPendingRetirements() {
        while (!UNSEALED.isEmpty()) {
            PendingRetirement first = UNSEALED.peekFirst();
            GpuDevice device = first.device();
            ensureCurrentDevice(device);

            List<AutoCloseable> resources = new ArrayList<>();
            for (PendingRetirement pending : UNSEALED) {
                if (pending.device() != device) break;
                resources.add(pending.resource());
            }

            // Create the fence before removing anything: if creation fails,
            // the unsealed requests remain available for a later collection.
            GpuFence fence = device.createCommandEncoder().createFence();
            for (int i = 0; i < resources.size(); i++) {
                UNSEALED.removeFirst();
            }
            SEALED.addLast(new RetirementBatch(device, resources, fence));
        }
    }

    private static RuntimeException closeBatch(
        RetirementBatch batch,
        RuntimeException failure,
        String message
    ) {
        for (AutoCloseable resource : batch.resources()) {
            try {
                resource.close();
            } catch (Exception exception) {
                failure = appendFailure(failure, message, exception);
            }
        }

        try {
            batch.fence().close();
        } catch (Exception exception) {
            failure = appendFailure(failure, "Failed to release a GPU retirement fence", exception);
        }
        return failure;
    }

    private static RuntimeException appendFailure(
        RuntimeException failure,
        String message,
        Exception exception
    ) {
        if (failure == null) return new IllegalStateException(message, exception);
        failure.addSuppressed(exception);
        return failure;
    }

    private static void ensureCurrentDevice(GpuDevice device) {
        if (RenderSystem.getDevice() != device) {
            throw new IllegalStateException(
                "GPU retirement queue contains resources from a different device; "
                    + "complete orderly shutdown or explicitly abandon retirements after device loss"
            );
        }
    }

    static int pendingCount() {
        RenderSystem.assertOnRenderThread();
        int count = UNSEALED.size();
        for (RetirementBatch batch : SEALED) {
            count = Math.addExact(count, batch.resources().size());
        }
        return count;
    }

    private record PendingRetirement(GpuDevice device, AutoCloseable resource) {
        private PendingRetirement {
            Objects.requireNonNull(device, "device");
            Objects.requireNonNull(resource, "resource");
        }
    }

    private record RetirementBatch(
        GpuDevice device,
        List<AutoCloseable> resources,
        GpuFence fence
    ) {
        private RetirementBatch {
            Objects.requireNonNull(device, "device");
            resources = List.copyOf(resources);
            if (resources.isEmpty()) throw new IllegalArgumentException("A retirement batch cannot be empty");
            Objects.requireNonNull(fence, "fence");
        }
    }
}
