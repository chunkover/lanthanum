package dev.chunkover.lanthanum.core.scene;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.math.Ray3;
import dev.chunkover.lanthanum.core.math.Transform3;
import dev.chunkover.lanthanum.core.math.Vec3;
import dev.chunkover.lanthanum.core.ui.UiElement;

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
    private SurfaceGeometry surfaceGeometry;
    private UiElement uiRoot;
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
        surfaceGeometry = new FlatSurfaceGeometry(bounds);
        return this;
    }

    public SpatialNode clearSurfaceBounds() {
        ensureAlive();
        surfaceBounds = null;
        surfaceGeometry = null;
        return this;
    }

    public Optional<SurfaceGeometry> surfaceGeometry() {
        ensureAlive();
        return Optional.ofNullable(surfaceGeometry);
    }

    /**
     * Returns the retained UI root rendered on this node's surface, if present.
     * The node references but does not own the UI tree; callers manage its lifecycle.
     */
    public Optional<UiElement> uiRoot() {
        ensureAlive();
        return Optional.ofNullable(uiRoot);
    }

    /** Associates a backend-neutral retained UI tree with this spatial surface. */
    public SpatialNode setUiRoot(UiElement uiRoot) {
        ensureAlive();
        Objects.requireNonNull(uiRoot, "uiRoot");
        if (uiRoot.isDisposed()) {
            throw new IllegalArgumentException("UI root has been disposed");
        }
        if (uiRoot.parent() != null) {
            throw new IllegalArgumentException("Spatial UI root must not have a parent");
        }
        this.uiRoot = uiRoot;
        return this;
    }

    public SpatialNode clearUiRoot() {
        ensureAlive();
        uiRoot = null;
        return this;
    }

    public SpatialNode setSurfaceGeometry(SurfaceGeometry geometry) {
        ensureAlive();
        surfaceGeometry = Objects.requireNonNull(geometry, "geometry");
        surfaceBounds = null;
        return this;
    }

    public SpatialNode clearSurfaceGeometry() {
        ensureAlive();
        surfaceGeometry = null;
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
        if (interactive && surfaceGeometry != null) {
            Transform3 world = worldTransform();
            Ray3 localRay = worldRay.inverseTransformedBy(world);
            Optional<SurfaceIntersection> intersection = surfaceGeometry.intersect(localRay);
            if (intersection.isPresent()) {
                SurfaceIntersection surfaceHit = intersection.get();
                validateIntersection(localRay, surfaceHit);
                Vec3 worldPoint = world.transformPoint(surfaceHit.localPoint());
                double worldDistance = worldRay.origin().distanceTo(worldPoint);
                nearest = new RayHit(
                    this,
                    worldDistance,
                    worldPoint,
                    surfaceHit.localPoint(),
                    surfaceHit.u(),
                    surfaceHit.v()
                );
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

    private static void validateIntersection(Ray3 ray, SurfaceIntersection hit) {
        Vec3 offset = hit.localPoint().subtract(ray.origin());
        double distance = offset.dot(ray.direction());
        if (distance < -1.0e-9) {
            throw new IllegalStateException("SurfaceGeometry returned an intersection behind the ray origin");
        }
        Vec3 projected = ray.pointAt(Math.max(0.0, distance));
        double tolerance = 1.0e-7 * Math.max(1.0, hit.localPoint().length());
        if (projected.distanceTo(hit.localPoint()) > tolerance) {
            throw new IllegalStateException("SurfaceGeometry returned a point outside the supplied ray");
        }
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
        uiRoot = null;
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
