package dev.chunkover.lanthanum.core.ui.render;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.ui.UiElement;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Extracts immutable, backend-neutral render commands from a retained UI tree.
 * Commands are emitted parent-first and children in insertion order.
 */
public final class UiRenderExtractor {
    public UiRenderList extract(UiElement root) {
        Objects.requireNonNull(root, "root");
        if (root.isDisposed()) throw new IllegalStateException("UI root has been disposed");
        List<UiRenderCommand> commands = new ArrayList<>();
        if (root.isVisible()) {
            Bounds2 rootBounds = root.bounds();
            Bounds2 absoluteRoot = new Bounds2(
                0, 0, rootBounds.width(), rootBounds.height()
            );
            visit(root, absoluteRoot, commands);
        }
        return new UiRenderList(commands);
    }

    private void visit(
        UiElement element,
        Bounds2 absoluteBounds,
        List<UiRenderCommand> output
    ) {
        UiVisual visual = element.visual();
        if (visual != null) {
            visual.emit(element.id(), absoluteBounds, output::add);
        }

        for (UiElement child : element.children()) {
            if (!child.isVisible()) continue;
            Bounds2 childLocal = child.bounds();
            Bounds2 childAbsolute = new Bounds2(
                absoluteBounds.minX() + childLocal.minX(),
                absoluteBounds.minY() + childLocal.minY(),
                absoluteBounds.minX() + childLocal.maxX(),
                absoluteBounds.minY() + childLocal.maxY()
            );
            visit(child, childAbsolute, output);
        }
    }
}
