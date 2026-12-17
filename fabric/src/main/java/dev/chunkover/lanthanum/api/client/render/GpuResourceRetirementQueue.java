package dev.chunkover.lanthanum.api.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.GpuFence;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.device.GpuDevice;

import java.util.ArrayDeque;
import java.util.Objects;

/**
 * Render-thread-only retirement queue for GPU objects referenced by submitted
 * Minecraft frame commands.
 *
 * <p>Each retirement records a fence in the current device command encoder.
 * The queue is polled on later frame extraction; resources are released only
 * after the fence reports completion. This avoids blocking the render thread.</p>
 */
final class GpuResourceRetirementQueue {
    private static final ArrayDeque<PendingRetirement> PENDING = new ArrayDeque<>();

    private GpuResourceRetirementQueue() {
    }

    static void retire(AutoCloseable resource) {
        RenderSystem.assertOnRenderThread();
        Objects.requireNonNull(resource, "resource");

        GpuDevice device = RenderSystem.getDevice();
        CommandEncoder encoder = device.createCommandEncoder();
        GpuFence fence = encoder.createFence();
        PENDING.addLast(new PendingRetirement(device, fence, resource));
    }

    static void collect() {
        RenderSystem.assertOnRenderThread();
        RuntimeException failure = null;

        while (!PENDING.isEmpty()) {
            PendingRetirement pending = PENDING.peekFirst();
            ensureCurrentDevice(pending);
            if (!pending.fence().awaitCompletion(0L)) break;

            PENDING.removeFirst();
            try {
                pending.resource().close();
            } catch (Exception exception) {
                if (failure == null) {
                    failure = new IllegalStateException("Failed to retire a GPU resource", exception);
                } else {
                    failure.addSuppressed(exception);
                }
            } finally {
                try {
                    pending.fence().close();
                } catch (Exception exception) {
                    if (failure == null) {
                        failure = new IllegalStateException("Failed to release a GPU retirement fence", exception);
                    } else {
                        failure.addSuppressed(exception);
                    }
                }
            }
        }

        if (failure != null) throw failure;
    }

    /**
     * Waits for every queued retirement to complete. This is intentionally
     * blocking and is reserved for orderly client shutdown while the GPU
     * device and render thread are still alive.
     */
    static void drain() {
        RenderSystem.assertOnRenderThread();
        RuntimeException failure = null;

        while (!PENDING.isEmpty()) {
            PendingRetirement pending = PENDING.peekFirst();
            ensureCurrentDevice(pending);
            if (!pending.fence().awaitCompletion(GpuFence.NO_TIMEOUT)) {
                throw new IllegalStateException(
                    "GPU retirement fence did not complete despite NO_TIMEOUT; "
                        + PENDING.size() + " retirement(s) remain queued"
                );
            }

            PENDING.removeFirst();
            try {
                pending.resource().close();
            } catch (Exception exception) {
                if (failure == null) {
                    failure = new IllegalStateException("Failed to drain a retired GPU resource", exception);
                } else {
                    failure.addSuppressed(exception);
                }
            } finally {
                try {
                    pending.fence().close();
                } catch (Exception exception) {
                    if (failure == null) {
                        failure = new IllegalStateException("Failed to release a GPU retirement fence", exception);
                    } else {
                        failure.addSuppressed(exception);
                    }
                }
            }
        }

        if (failure != null) throw failure;
    }

    /**
     * Drops bookkeeping for a device that has already been destroyed.
     * Neither its fences nor its resources may be closed through the replacement
     * device; native teardown belongs to the lost device's destruction.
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
        var iterator = PENDING.iterator();
        while (iterator.hasNext()) {
            PendingRetirement pending = iterator.next();
            if (pending.device() == lostDevice) {
                iterator.remove();
                abandoned++;
            }
        }
        return abandoned;
    }

    private static void ensureCurrentDevice(PendingRetirement pending) {
        if (RenderSystem.getDevice() != pending.device()) {
            throw new IllegalStateException(
                "GPU retirement queue contains a fence from a different device; "
                    + "complete orderly drain or explicitly abandon retirements after device loss"
            );
        }
    }

    static int pendingCount() {
        RenderSystem.assertOnRenderThread();
        return PENDING.size();
    }

    private record PendingRetirement(GpuDevice device, GpuFence fence, AutoCloseable resource) {
        private PendingRetirement {
            Objects.requireNonNull(device, "device");
            Objects.requireNonNull(fence, "fence");
            Objects.requireNonNull(resource, "resource");
        }
    }
}
