package dev.chunkover.lanthanum.core.runtime;

import dev.chunkover.lanthanum.core.placement.PlacementContext;
import dev.chunkover.lanthanum.core.placement.PlacementStrategy;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Single-owner runtime for spatial scene instances.
 *
 * This class is intentionally not thread-safe. A platform adapter must call
 * update and mutate owned scenes from its designated client/runtime thread.
 */
public final class SpatialRuntime implements AutoCloseable {
    private final List<SpatialInstance> instances = new ArrayList<>();
    private boolean closed;

    public SpatialInstance createInstance(PlacementStrategy placement) {
        ensureOpen();
        SpatialInstance instance = new SpatialInstance(placement);
        instances.add(instance);
        return instance;
    }

    public boolean removeInstance(SpatialInstance instance) {
        ensureOpen();
        Objects.requireNonNull(instance, "instance");
        if (instances.remove(instance)) {
            instance.dispose();
            return true;
        }
        return false;
    }

    public List<SpatialInstance> instances() {
        ensureOpen();
        return List.copyOf(instances);
    }

    /** Resolves every instance against one immutable platform pose snapshot. */
    public int update(PlacementContext context) {
        ensureOpen();
        Objects.requireNonNull(context, "context");
        int available = 0;
        for (SpatialInstance instance : List.copyOf(instances)) {
            if (instance.update(context)) available++;
        }
        return available;
    }

    public boolean isClosed() {
        return closed;
    }

    @Override
    public void close() {
        if (closed) return;
        for (SpatialInstance instance : List.copyOf(instances)) instance.dispose();
        instances.clear();
        closed = true;
    }

    private void ensureOpen() {
        if (closed) throw new IllegalStateException("SpatialRuntime has been closed");
    }
}
