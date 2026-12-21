package dev.chunkover.lanthanum.core.ui;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.math.Ray3;
import dev.chunkover.lanthanum.core.scene.RayHit;
import dev.chunkover.lanthanum.core.scene.SpatialNode;
import dev.chunkover.lanthanum.core.scene.SpatialScene;
import dev.chunkover.lanthanum.core.ui.event.PointerButton;
import dev.chunkover.lanthanum.core.ui.event.PointerEventData;
import dev.chunkover.lanthanum.core.ui.event.PointerSource;
import dev.chunkover.lanthanum.core.ui.event.UiEventDispatcher;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Bridges world-space scene ray hits to logical UI pointer events.
 *
 * The nearest spatial surface occludes surfaces behind it, whether or not the
 * nearer surface has a UI registration. Surface local +Y maps to logical UI
 * top (Y=0); local -Y maps to logical UI bottom.
 *
 * <p>This router owns its {@link UiPointerRouter}, including when one is
 * supplied through the constructor. Pointer state must be manipulated through
 * this router so spatial-surface ownership and logical pointer state stay in
 * sync; closing this router also closes the supplied pointer router.</p>
 */
public final class SpatialUiRouter implements AutoCloseable {
    private final Map<SpatialNode, Surface> surfaces = new HashMap<>();
    private final Map<Integer, SpatialNode> activeSurfaces = new HashMap<>();
    private final Map<Integer, Object> pointerTransitions = new HashMap<>();
    private final Map<SpatialNode, Object> registrationTransitions = new HashMap<>();
    private final UiPointerRouter pointerRouter;
    private boolean closed;

    public SpatialUiRouter() {
        this(new UiPointerRouter());
    }

    public SpatialUiRouter(Consumer<UiElement> pressFocusHandler) {
        this(new UiPointerRouter(
            new UiHitTester(), new UiEventDispatcher(), 4.0,
            Objects.requireNonNull(pressFocusHandler, "pressFocusHandler")
        ));
    }

    /**
     * Creates a spatial router that takes ownership of the supplied pointer
     * router. Callers must route and cancel pointers through this instance
     * rather than manipulating the supplied router directly.
     *
     * @param pointerRouter pointer router whose lifecycle is owned by this instance
     */
    public SpatialUiRouter(UiPointerRouter pointerRouter) {
        this.pointerRouter = Objects.requireNonNull(pointerRouter, "pointerRouter");
    }

    public SpatialUiRouter register(
        SpatialNode node,
        UiElement root,
        double logicalWidth,
        double logicalHeight
    ) {
        ensureOpen();
        Objects.requireNonNull(node, "node");
        Objects.requireNonNull(root, "root");
        if (node.surfaceGeometry().isEmpty()) {
            throw new IllegalArgumentException("Spatial node must have surface geometry");
        }
        if (!node.isInteractive()) {
            throw new IllegalArgumentException("Spatial node must be interactive for pointer routing");
        }
        if (root.isDisposed()) {
            throw new IllegalArgumentException("UI root has been disposed");
        }
        if (!Double.isFinite(logicalWidth) || !Double.isFinite(logicalHeight)
            || logicalWidth <= 0.0 || logicalHeight <= 0.0) {
            throw new IllegalArgumentException("Logical surface dimensions must be finite and positive");
        }
        Bounds2 rootBounds = root.bounds();
        if (Math.abs(rootBounds.minX()) > 1.0e-9
            || Math.abs(rootBounds.minY()) > 1.0e-9
            || Math.abs(rootBounds.width() - logicalWidth) > 1.0e-9
            || Math.abs(rootBounds.height() - logicalHeight) > 1.0e-9) {
            throw new IllegalArgumentException(
                "UI root bounds must start at (0, 0) and match the logical surface dimensions"
            );
        }
        Surface replacement = new Surface(root, logicalWidth, logicalHeight);
        Object transition = new Object();
        registrationTransitions.put(node, transition);
        Surface previous = surfaces.get(node);
        if (previous != null && !previous.equals(replacement)) {
            // A logical surface replacement changes the coordinate space and
            // ownership of every in-flight pointer sequence on this node.
            // Cancel before publishing the replacement so no press/capture
            // can leak from the old UI root into the new one.
            Throwable failure = cancelPointersForNode(node, transition);
            if (registrationTransitions.get(node) == transition) {
                surfaces.put(node, replacement);
                registrationTransitions.remove(node, transition);
            }
            rethrowFailure(failure);
            return this;
        }
        if (registrationTransitions.get(node) == transition) {
            surfaces.put(node, replacement);
            registrationTransitions.remove(node, transition);
        }
        return this;
    }

    public boolean unregister(SpatialNode node) {
        ensureOpen();
        if (surfaces.remove(node) == null) return false;
        registrationTransitions.remove(node);
        Throwable failure = cancelPointersForNode(node, null);
        rethrowFailure(failure);
        return true;
    }

    public Optional<RayHit> move(SpatialScene scene, int pointerId, Ray3 ray) {
        return move(scene, pointerId, ray, PointerSource.MOUSE);
    }

    public Optional<RayHit> move(
        SpatialScene scene, int pointerId, Ray3 ray, PointerSource source
    ) {
        Objects.requireNonNull(source, "source");
        Resolved resolved = resolve(scene, pointerId, ray).orElse(null);
        if (resolved == null) return Optional.empty();
        pointerRouter.move(
            resolved.surface.root,
            PointerEventData.position(pointerId, source, resolved.x, resolved.y)
        );
        return Optional.of(resolved.hit);
    }

    public Optional<RayHit> press(
        SpatialScene scene, int pointerId, Ray3 ray, PointerButton button
    ) {
        return press(scene, pointerId, ray, button, PointerSource.MOUSE);
    }

    public Optional<RayHit> press(
        SpatialScene scene, int pointerId, Ray3 ray, PointerButton button, PointerSource source
    ) {
        Objects.requireNonNull(source, "source");
        Resolved resolved = resolve(scene, pointerId, ray).orElse(null);
        if (resolved == null) return Optional.empty();
        pointerRouter.press(
            resolved.surface.root,
            PointerEventData.button(pointerId, source, resolved.x, resolved.y, button)
        );
        return Optional.of(resolved.hit);
    }

    public Optional<RayHit> release(
        SpatialScene scene, int pointerId, Ray3 ray, PointerButton button
    ) {
        return release(scene, pointerId, ray, button, PointerSource.MOUSE);
    }

    public Optional<RayHit> release(
        SpatialScene scene, int pointerId, Ray3 ray, PointerButton button, PointerSource source
    ) {
        Objects.requireNonNull(source, "source");
        Resolved resolved = resolve(scene, pointerId, ray).orElse(null);
        if (resolved == null) return Optional.empty();
        pointerRouter.release(
            resolved.surface.root,
            PointerEventData.button(pointerId, source, resolved.x, resolved.y, button)
        );
        return Optional.of(resolved.hit);
    }

    public Optional<RayHit> scroll(
        SpatialScene scene, int pointerId, Ray3 ray, double scrollX, double scrollY
    ) {
        return scroll(scene, pointerId, ray, scrollX, scrollY, PointerSource.MOUSE);
    }

    public Optional<RayHit> scroll(
        SpatialScene scene,
        int pointerId,
        Ray3 ray,
        double scrollX,
        double scrollY,
        PointerSource source
    ) {
        Objects.requireNonNull(source, "source");
        Resolved resolved = resolve(scene, pointerId, ray).orElse(null);
        if (resolved == null) return Optional.empty();
        pointerRouter.scroll(
            resolved.surface.root,
            PointerEventData.scroll(pointerId, source, resolved.x, resolved.y, scrollX, scrollY)
        );
        return Optional.of(resolved.hit);
    }

    /** Captures subsequent movement and release for an active pointer to an element in its current UI root. */
    public boolean capturePointer(int pointerId, UiElement target) {
        ensureOpen();
        return pointerRouter.capturePointer(pointerId, target);
    }

    /** Releases pointer-wide capture without ending the active button sequence. */
    public boolean releasePointerCapture(int pointerId) {
        ensureOpen();
        return pointerRouter.releasePointerCapture(pointerId);
    }

    public boolean cancel(int pointerId) {
        ensureOpen();
        pointerTransitions.remove(pointerId);
        activeSurfaces.remove(pointerId);
        return pointerRouter.cancel(pointerId);
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        activeSurfaces.clear();
        pointerTransitions.clear();
        registrationTransitions.clear();
        surfaces.clear();
        pointerRouter.close();
    }


    private Throwable cancelPointersForNode(SpatialNode node, Object expectedRegistrationTransition) {
        Map<Integer, Object> snapshot = new HashMap<>();
        for (Map.Entry<Integer, SpatialNode> entry : Map.copyOf(activeSurfaces).entrySet()) {
            if (entry.getValue() == node) {
                snapshot.put(entry.getKey(), pointerTransitions.get(entry.getKey()));
            }
        }

        Throwable failure = null;
        for (Map.Entry<Integer, Object> entry : snapshot.entrySet()) {
            int pointerId = entry.getKey();
            // A cancellation callback may route this pointer again. Do not let
            // the old registration teardown cancel that replacement sequence.
            if (activeSurfaces.get(pointerId) != node
                || pointerTransitions.get(pointerId) != entry.getValue()) continue;
            if (expectedRegistrationTransition != null
                && registrationTransitions.get(node) != expectedRegistrationTransition) break;
            try {
                cancel(pointerId);
            } catch (RuntimeException | Error exception) {
                if (failure == null) failure = exception;
                else if (failure != exception) failure.addSuppressed(exception);
            }
        }
        return failure;
    }

    private static void rethrowFailure(Throwable failure) {
        if (failure instanceof RuntimeException runtimeException) throw runtimeException;
        if (failure instanceof Error error) throw error;
    }

    private Optional<Resolved> resolve(SpatialScene scene, int pointerId, Ray3 ray) {
        ensureOpen();
        Objects.requireNonNull(scene, "scene");
        Objects.requireNonNull(ray, "ray");
        Object transition = new Object();
        pointerTransitions.put(pointerId, transition);
        Optional<RayHit> hit = scene.hitTest(ray);
        if (hit.isEmpty()) {
            cancel(pointerId);
            return Optional.empty();
        }

        SpatialNode node = hit.get().node();
        Surface surface = surfaces.get(node);
        if (surface == null) {
            cancel(pointerId);
            return Optional.empty();
        }
        if (surface.root.isDisposed()) {
            // UiElement currently has no disposal-listener contract, so retire
            // the registration when the next spatial sample observes disposal.
            // Remove conditionally: a reentrant registration may already have
            // replaced this exact surface while hit testing was in progress.
            surfaces.remove(node, surface);
            registrationTransitions.remove(node);
            cancel(pointerId);
            return Optional.empty();
        }
        // A nested route during a surface-replacement cancellation callback
        // supersedes the pending outer registration. It must not be followed
        // by publication of a replacement that would orphan this new pointer
        // sequence on the previously registered root.
        registrationTransitions.remove(node);

        SpatialNode previous = activeSurfaces.get(pointerId);
        if (previous != null && previous != node) {
            // Detach the old surface before notifying listeners. A callback may
            // synchronously route this pointer to a different surface.
            activeSurfaces.remove(pointerId);
            pointerRouter.cancel(pointerId);
            if (pointerTransitions.get(pointerId) != transition) return Optional.empty();
        }
        if (pointerTransitions.get(pointerId) != transition) return Optional.empty();
        activeSurfaces.put(pointerId, node);

        double x = hit.get().u() * surface.logicalWidth;
        double y = (1.0 - hit.get().v()) * surface.logicalHeight;
        return Optional.of(new Resolved(hit.get(), surface, x, y));
    }

    private void ensureOpen() {
        if (closed) throw new IllegalStateException("SpatialUiRouter has been closed");
    }

    private record Surface(UiElement root, double logicalWidth, double logicalHeight) {}
    private record Resolved(RayHit hit, Surface surface, double x, double y) {}
}
