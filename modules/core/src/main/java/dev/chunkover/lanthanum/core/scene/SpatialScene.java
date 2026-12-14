package dev.chunkover.lanthanum.core.scene;

import dev.chunkover.lanthanum.core.math.Ray3;

import java.util.Objects;
import java.util.Optional;

/** Owns the root of a spatial scene graph. */
public final class SpatialScene implements AutoCloseable {
    private final SpatialNode root = new SpatialNode();
    private boolean disposed;

    public SpatialNode root() {
        ensureAlive();
        return root;
    }

    public Optional<RayHit> hitTest(Ray3 worldRay) {
        ensureAlive();
        return root.hitTest(Objects.requireNonNull(worldRay, "worldRay"), true);
    }

    public boolean isDisposed() {
        return disposed;
    }

    @Override
    public void close() {
        if (!disposed) {
            root.dispose();
            disposed = true;
        }
    }

    private void ensureAlive() {
        if (disposed) {
            throw new IllegalStateException("SpatialScene has been disposed");
        }
    }
}
