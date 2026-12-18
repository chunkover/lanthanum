package dev.chunkover.lanthanum.api.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.GpuDevice;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceId;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalLong;

/**
 * Aggregates logical GPU resource usage across the render passes that an
 * application groups into one submission unit.
 *
 * <p>The host owns the grouping boundary: record each pass that contributes
 * commands to the same intended submission, then call {@link #finish()} to
 * obtain an immutable inventory. This class does not submit commands, create
 * fences, retain native resources, or prove GPU completion.</p>
 */
public final class GpuSubmissionResourceTracker {
    private final GpuDevice device;
    private final Map<RenderResourceId, GpuRenderPass.ResourceUse> resources =
        new LinkedHashMap<>();
    private boolean finished;

    public GpuSubmissionResourceTracker() {
        RenderSystem.assertOnRenderThread();
        this.device = RenderSystem.getDevice();
    }

    /**
     * Adds all facade-tracked resources from a pass to this submission unit.
     * Repeated logical IDs are emitted once, in first-use order.
     *
     * <p>If the same logical ID is observed with different captured generations,
     * the operation fails: one submission inventory must not silently combine
     * distinct realizations of the same logical resource. If any observation
     * lacks a captured generation, the aggregate generation remains unknown.</p>
     */
    public GpuSubmissionResourceTracker record(GpuRenderPass pass) {
        ensureOpen();
        Objects.requireNonNull(pass, "pass");

        Map<RenderResourceId, GpuRenderPass.ResourceUse> staged = new LinkedHashMap<>(resources);
        for (GpuRenderPass.ResourceUse use : pass.referencedResources()) {
            GpuRenderPass.ResourceUse previous = staged.get(use.id());
            if (previous == null) {
                staged.put(use.id(), use);
                continue;
            }

            OptionalLong previousGeneration = previous.generation();
            OptionalLong currentGeneration = use.generation();
            if (previousGeneration.isPresent()
                && currentGeneration.isPresent()
                && previousGeneration.getAsLong() != currentGeneration.getAsLong()) {
                throw new IllegalStateException(
                    "Submission uses multiple realizations of GPU resource "
                        + use.id() + ": generations "
                        + previousGeneration.getAsLong() + " and "
                        + currentGeneration.getAsLong()
                );
            }

            if (previousGeneration.isEmpty() || currentGeneration.isEmpty()) {
                staged.put(use.id(), new GpuRenderPass.ResourceUse(
                    use.id(),
                    OptionalLong.empty()
                ));
            }
        }
        resources.clear();
        resources.putAll(staged);
        return this;
    }

    /**
     * Finalizes this tracker and returns its immutable logical resource inventory.
     * The tracker cannot accept additional passes after this call.
     */
    public Snapshot finish() {
        ensureOpen();
        finished = true;
        return new Snapshot(new ArrayList<>(resources.values()));
    }

    private void ensureOpen() {
        RenderSystem.assertOnRenderThread();
        if (finished) {
            throw new IllegalStateException("GPU submission resource tracker is already finished");
        }
        if (RenderSystem.getDevice() != device) {
            throw new IllegalStateException(
                "GPU submission resource tracker cannot cross GPU device replacement"
            );
        }
    }

    /** Immutable logical resource inventory for one host-defined submission unit. */
    public record Snapshot(List<GpuRenderPass.ResourceUse> resources) {
        public Snapshot {
            resources = List.copyOf(Objects.requireNonNull(resources, "resources"));
            Map<RenderResourceId, OptionalLong> seen = new LinkedHashMap<>();
            for (GpuRenderPass.ResourceUse use : resources) {
                Objects.requireNonNull(use, "resource use");
                if (seen.putIfAbsent(use.id(), use.generation()) != null) {
                    throw new IllegalArgumentException(
                        "Submission snapshot contains duplicate resource ID " + use.id()
                    );
                }
            }
        }

        public int size() {
            return resources.size();
        }

        public boolean isEmpty() {
            return resources.isEmpty();
        }

        /**
         * Returns resource IDs whose captured generation is absent from or differs
         * from the supplied current dependency snapshot. Entries without a
         * captured generation cannot be checked and are reported separately by
         * {@link #unverifiedResources()}.
         */
        public List<RenderResourceId> staleResources(
            GpuResourceDependencySnapshot currentDependencies
        ) {
            GpuResourceDependencySnapshot current = Objects.requireNonNull(
                currentDependencies, "currentDependencies"
            ).requireCurrent();
            List<RenderResourceId> stale = new ArrayList<>();
            for (GpuRenderPass.ResourceUse use : resources) {
                OptionalLong expected = use.generation();
                if (expected.isEmpty()) continue;
                OptionalLong actual = current.generationOf(use.id());
                if (actual.isEmpty() || actual.getAsLong() != expected.getAsLong()) {
                    stale.add(use.id());
                }
            }
            return List.copyOf(stale);
        }

        /** Returns IDs whose pass inventory did not capture a store-local generation. */
        public List<RenderResourceId> unverifiedResources() {
            List<RenderResourceId> unverified = new ArrayList<>();
            for (GpuRenderPass.ResourceUse use : resources) {
                if (use.generation().isEmpty()) unverified.add(use.id());
            }
            return List.copyOf(unverified);
        }

        /**
         * Returns true only when every resource has a captured generation and
         * every generation still matches the supplied current dependency snapshot.
         */
        public boolean isFullyCurrentAgainst(GpuResourceDependencySnapshot currentDependencies) {
            return staleResources(currentDependencies).isEmpty() && unverifiedResources().isEmpty();
        }
    }
}
