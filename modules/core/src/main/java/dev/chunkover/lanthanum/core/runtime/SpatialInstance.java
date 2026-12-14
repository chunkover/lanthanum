package dev.chunkover.lanthanum.core.runtime;

import dev.chunkover.lanthanum.core.math.Transform3;
import dev.chunkover.lanthanum.core.placement.PlacementContext;
import dev.chunkover.lanthanum.core.placement.PlacementStrategy;
import dev.chunkover.lanthanum.core.scene.SpatialScene;

import java.util.Objects;
import java.util.Optional;

/**
 * Runtime-owned scene paired with a placement strategy.
 *
 * When an anchor is unavailable, the last transform is retained for continuity
 * but the instance is marked unavailable and must be skipped by render/input
 * adapters until a later update resolves its placement again.
 */
public final class SpatialInstance {
    private final SpatialScene scene;
    private PlacementStrategy placement;
    private boolean available;
    private boolean disposed;

    SpatialInstance(PlacementStrategy placement) {
        this.scene = new SpatialScene();
        this.placement = Objects.requireNonNull(placement, "placement");
    }

    public SpatialScene scene() {
        ensureAlive();
        return scene;
    }

    public PlacementStrategy placement() {
        ensureAlive();
        return placement;
    }

    public SpatialInstance setPlacement(PlacementStrategy placement) {
        ensureAlive();
        this.placement = Objects.requireNonNull(placement, "placement");
        available = false;
        return this;
    }

    public boolean isAvailable() {
        return !disposed && available;
    }

    public boolean isDisposed() {
        return disposed;
    }

    boolean update(PlacementContext context) {
        ensureAlive();
        Optional<Transform3> resolved = placement.resolve(context);
        if (resolved.isEmpty()) {
            available = false;
            return false;
        }
        scene.root().setLocalTransform(resolved.get());
        available = true;
        return true;
    }

    void dispose() {
        if (disposed) return;
        available = false;
        scene.close();
        disposed = true;
    }

    private void ensureAlive() {
        if (disposed) throw new IllegalStateException("SpatialInstance has been disposed");
    }
}
