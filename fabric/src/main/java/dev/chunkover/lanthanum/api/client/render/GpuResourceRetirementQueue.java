package dev.chunkover.lanthanum.api.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.GpuFence;
import com.mojang.renderpearl.api.device.GpuDevice;

import java.util.ArrayDeque;
import java.util.Objects;

/**
 * Render-thread-only retirement queue for GPU objects referenced by submitted
 * Minecraft frame commands.
 *
 * <p>Retirement requests are queued immediately, but fences are created later
 * at the frame-extraction collection boundary. This avoids calling
 * {@code createFence()} while an application render pass is still open. The
 * fence captures the current device submission; resources are released only
 * after that submission completes.</p>
 */
final class GpuResourceRetirementQueue {
    private static final ArrayDeque<PendingRetirement> PENDING = new ArrayDeque<>();

    private GpuResourceRetirementQueue() {
    }

    static void retire(GpuDevice ownerDevice, AutoCloseable resource) {
        RenderSystem.assertOnRenderThread();
        Objects.requireNonNull(ownerDevice, "ownerDevice");
        Objects.requireNonNull(resource, "resource");

        GpuDevice activeDevice = RenderSystem.getDevice();
        if (activeDevice != ownerDevice) {
            throw new IllegalStateException(
                "Cannot retire a GPU resource through a different device"
            );
        }
        PENDING.addLast(new PendingRetirement(ownerDevice, resource));
    }

    static void collect() {
        RenderSystem.assertOnRenderThread();
        sealPendingRetirements();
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
     * Performs a non-blocking final retirement pass before Minecraft destroys
     * the GPU device. Only already-signaled fences are safe to release here.
     *
     * <p>Unsealed retirements are deliberately not fenced: a shutdown callback
     * may run after the final frame submission, so a newly-created fence could
     * target a submission that will never be submitted. Incomplete retirements
     * are left to device teardown, which owns all remaining native allocations.</p>
     */
    static int shutdown() {
        RenderSystem.assertOnRenderThread();
        RuntimeException failure = null;
        int abandoned = 0;

        while (!PENDING.isEmpty()) {
            PendingRetirement pending = PENDING.removeFirst();
            GpuFence fence = pending.fenceOrNull();
            if (fence == null) {
                abandoned++;
                continue;
            }

            try {
                ensureCurrentDevice(pending);
                if (!fence.awaitCompletion(0L)) {
                    abandoned++;
                    continue;
                }

                try {
                    pending.resource().close();
                } catch (Exception exception) {
                    if (failure == null) {
                        failure = new IllegalStateException(
                            "Failed to release a completed GPU retirement during shutdown",
                            exception
                        );
                    } else {
                        failure.addSuppressed(exception);
                    }
                } finally {
                    try {
                        fence.close();
                    } catch (Exception exception) {
                        if (failure == null) {
                            failure = new IllegalStateException(
                                "Failed to release a completed GPU retirement fence during shutdown",
                                exception
                            );
                        } else {
                            failure.addSuppressed(exception);
                        }
                    }
                }
            } catch (RuntimeException exception) {
                // Device teardown is now responsible for any allocation/fence
                // whose completion cannot be established safely.
                abandoned++;
                if (failure == null) {
                    failure = new IllegalStateException(
                        "Could not safely finalize a GPU retirement during shutdown",
                        exception
                    );
                } else {
                    failure.addSuppressed(exception);
                }
            }
        }

        if (failure != null) throw failure;
        return abandoned;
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

    /**
     * Inserts completion markers only at the collection/shutdown boundary,
     * when callers are expected to have closed any active RenderPass.
     * RenderPearl's device returns its shared frame encoder, so the resulting
     * fence tracks the submission containing previously recorded commands.
     */
    private static void sealPendingRetirements() {
        for (PendingRetirement pending : PENDING) {
            if (pending.fenceOrNull() != null) continue;
            ensureCurrentDevice(pending);
            pending.fence(RenderSystem.getDevice().createCommandEncoder().createFence());
        }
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

    private static final class PendingRetirement {
        private final GpuDevice device;
        private final AutoCloseable resource;
        private GpuFence fence;

        private PendingRetirement(GpuDevice device, AutoCloseable resource) {
            this.device = Objects.requireNonNull(device, "device");
            this.resource = Objects.requireNonNull(resource, "resource");
        }

        private GpuDevice device() { return device; }
        private AutoCloseable resource() { return resource; }
        private GpuFence fence() {
            if (fence == null) throw new IllegalStateException("GPU retirement has not been sealed");
            return fence;
        }
        private GpuFence fenceOrNull() { return fence; }
        private void fence(GpuFence fence) { this.fence = Objects.requireNonNull(fence, "fence"); }
    }
}
