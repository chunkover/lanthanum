package dev.chunkover.lanthanum.core.ui;

import dev.chunkover.lanthanum.core.geometry.Bounds2;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Resolves a logical 2D point to the topmost element in a retained UI tree.
 *
 * Children are visited in reverse insertion order (last child is visually
 * topmost). Overflow is not clipped: descendants may receive hits outside a
 * parent's own bounds until an explicit clipping model is implemented.
 */
public final class UiHitTester {
    public Optional<UiElement> hitTest(UiElement root, double x, double y) {
        Objects.requireNonNull(root, "root");
        if (!Double.isFinite(x) || !Double.isFinite(y)) {
            throw new IllegalArgumentException("Pointer coordinates must be finite");
        }
        if (root.isDisposed()) throw new IllegalStateException("UI root has been disposed");
        if (!root.isEffectivelyVisibleAndEnabled()) return Optional.empty();
        return hitTestElement(root, x, y, true);
    }

    private Optional<UiElement> hitTestElement(
        UiElement element,
        double localX,
        double localY,
        boolean root
    ) {
        List<UiElement> children = element.children();
        for (int i = children.size() - 1; i >= 0; i--) {
            UiElement child = children.get(i);
            if (!child.isEffectivelyVisibleAndEnabled()) continue;
            Bounds2 childBounds = child.bounds();
            Optional<UiElement> descendant = hitTestElement(
                child,
                localX - childBounds.minX(),
                localY - childBounds.minY(),
                false
            );
            if (descendant.isPresent()) return descendant;
        }

        Bounds2 bounds = element.bounds();
        boolean contains = root
            ? bounds.contains(localX, localY)
            : localX >= 0.0 && localY >= 0.0
                && localX <= bounds.width() && localY <= bounds.height();
        return contains && element.isHitTestEnabled()
            ? Optional.of(element)
            : Optional.empty();
    }
}
