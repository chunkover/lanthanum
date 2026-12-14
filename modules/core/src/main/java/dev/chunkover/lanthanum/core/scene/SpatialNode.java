package dev.chunkover.lanthanum.core.scene;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.math.Ray3;
import dev.chunkover.lanthanum.core.math.Transform3;
import dev.chunkover.lanthanum.core.math.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Mutable scene-graph node. Mutations are expected to be serialized by the
 * owning runtime; this class is intentionally not thread-safe.
 */
public final class SpatialNode {
    private static final AtomicLong NEXT_ID = new AtomicLong(1);

    private final long id = NEXT_ID.getAndIncrement();
    private final List<SpatialNode> children = new ArrayList<>();
    private SpatialNode parent;
    private Transform3 localTransform = Transform3.IDENTITY;
    private Bounds2 surfaceBounds;
    private boolean visible = true;
    private boolean interactive = true;
    private boolean disposed;

    public long id() {
        return id;
    }

    public Optional<SpatialNode> parent() {
        return Optional.ofNullable(parent);
    }

    public List<SpatialNode> children() {
        ensureAlive();
        return List.copyOf(children);
    }

    public Transform3 localTransform() {
        ensureAlive();
        return localTransform;
    }

    public SpatialNode setLocalTransform(Transform3 transform) {
        ensureAlive();
        localTransform = Objects.requireNonNull(transform, "transform");
        return this;
    }

    public Optional<Bounds2> surfaceBounds() {
        ensureAlive();
        return Optional.ofNullable(surfaceBounds);
    }

    public SpatialNode setSurfaceBounds(Bounds2 bounds) {
        ensureAlive();
        surfaceBounds = Objects.requireNonNull(bounds, "bounds");
        return this;
    }

    public SpatialNode clearSurfaceBounds() {
        ensureAlive();
        surfaceBounds = null;
        return this;
    }

    public boolean isVisible() {
        return !disposed && visible;
    }

    public SpatialNode setVisible(boolean visible) {
        ensureAlive();
        this.visible = visible;
        return this;
    }

    public boolean isInteractive() {
        return !disposed && interactive;
    }

    public SpatialNode setInteractive(boolean interactive) {
        ensureAlive();
        this.interactive = interactive;
        return this;
    }

    public boolean isDisposed() {
        return disposed;
    }

    public SpatialNode addChild(SpatialNode child) {
        ensureAlive();
        Objects.requireNonNull(child, "child").ensureAlive();
        if (child == this || isAncestorOf(child, this)) {
            throw new IllegalArgumentException("Adding this child would create a scene-graph cycle");
        }
        if (child.parent == this) {
            return this;
        }
        if (child.parent != null) {
            child.parent.removeChild(child);
        }
        children.add(child);
        child.parent = this;
        return this;
    }

    public boolean removeChild(SpatialNode child) {
        ensureAlive();
        if (children.remove(child)) {
            child.parent = null;
            return true;
        }
        return false;
    }

    public Transform3 worldTransform() {
        ensureAlive();
        return parent == null
            ? localTransform
            : parent.worldTransform().combine(localTransform);
    }

    Optional<RayHit> hitTest(Ray3 worldRay, boolean ancestorsVisible) {
        if (disposed || !visible || !ancestorsVisible) {
            return Optional.empty();
        }

        RayHit nearest = null;
        if (interactive && surfaceBounds != null) {
            Transform3 world = worldTransform();
            Ray3 localRay = worldRay.inverseTransformedBy(world);

            // The front face points toward local +Z, so a front-side ray travels in -Z.
            if (localRay.direction().z() < -1.0e-12) {
                double localDistance = -localRay.origin().z() / localRay.direction().z();
                if (localDistance >= 0.0) {
                    Vec3 localPoint = localRay.pointAt(localDistance);
                    if (surfaceBounds.contains(localPoint.x(), localPoint.y())) {
                        Vec3 worldPoint = world.transformPoint(localPoint);
                        double worldDistance = worldRay.origin().distanceTo(worldPoint);
                        nearest = new RayHit(this, worldDistance, worldPoint, localPoint);
                    }
                }
            }
        }

        for (SpatialNode child : children) {
            Optional<RayHit> candidate = child.hitTest(worldRay, true);
            if (candidate.isPresent()
                && (nearest == null || candidate.get().distance() < nearest.distance())) {
                nearest = candidate.get();
            }
        }
        return Optional.ofNullable(nearest);
    }

    public void dispose() {
        if (disposed) {
            return;
        }
        if (parent != null) {
            parent.removeChild(this);
        }
        for (SpatialNode child : List.copyOf(children)) {
            child.dispose();
        }
        children.clear();
        disposed = true;
    }

    private static boolean isAncestorOf(SpatialNode possibleAncestor, SpatialNode node) {
        SpatialNode current = node.parent;
        while (current != null) {
            if (current == possibleAncestor) {
                return true;
            }
            current = current.parent;
        }
        return false;
    }

    private void ensureAlive() {
        if (disposed) {
            throw new IllegalStateException("SpatialNode " + id + " has been disposed");
        }
    }
}
