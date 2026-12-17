package dev.chunkover.lanthanum.api.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.GpuFence;
import com.mojang.renderpearl.api.commands.CommandEncoder;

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

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        GpuFence fence = encoder.createFence();
        PENDING.addLast(new PendingRetirement(fence, resource));
    }

    static void collect() {
        RenderSystem.assertOnRenderThread();
        RuntimeException failure = null;

        while (!PENDING.isEmpty()) {
            PendingRetirement pending = PENDING.peekFirst();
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

    static int pendingCount() {
        RenderSystem.assertOnRenderThread();
        return PENDING.size();
    }

    private record PendingRetirement(GpuFence fence, AutoCloseable resource) {
        private PendingRetirement {
            Objects.requireNonNull(fence, "fence");
            Objects.requireNonNull(resource, "resource");
        }
    }
}
