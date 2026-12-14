package dev.chunkover.lanthanum.core.ui.layout;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.ui.UiElement;

import java.util.List;
import java.util.Objects;

/**
 * Deterministic horizontal or vertical stack layout.
 *
 * Child bounds are expressed in the container's local coordinate system,
 * starting at (0, 0), regardless of the container's position in its parent.
 * Main-axis sizes use preferred child sizes. Cross-axis alignment may stretch
 * children to the available content extent. Overflow is not clipped.
 */
public record StackLayout(
    StackDirection direction,
    double spacing,
    Insets padding,
    CrossAxisAlignment crossAxisAlignment
) implements Layout {
    public StackLayout {
        Objects.requireNonNull(direction, "direction");
        Objects.requireNonNull(padding, "padding");
        Objects.requireNonNull(crossAxisAlignment, "crossAxisAlignment");
        if (!Double.isFinite(spacing) || spacing < 0.0) {
            throw new IllegalArgumentException("Spacing must be finite and non-negative");
        }
    }

    @Override
    public void arrange(UiElement container) {
        Bounds2 bounds = container.bounds();
        double left = padding.left();
        double top = padding.top();
        double right = bounds.width() - padding.right();
        double bottom = bounds.height() - padding.bottom();

        List<UiElement> children = container.children().stream()
            .filter(UiElement::isVisible)
            .toList();
        if (!children.isEmpty() && (right <= left || bottom <= top)) {
            throw new IllegalStateException("Stack padding leaves no positive content area");
        }

        double cursor = direction == StackDirection.HORIZONTAL ? left : top;
        for (UiElement child : children) {
            Size2 preferred = child.preferredSize();
            Bounds2 childBounds;
            if (direction == StackDirection.HORIZONTAL) {
                double height = crossSize(preferred.height(), bottom - top);
                double y = alignedStart(top, bottom, height);
                childBounds = new Bounds2(cursor, y, cursor + preferred.width(), y + height);
                cursor += preferred.width() + spacing;
            } else {
                double width = crossSize(preferred.width(), right - left);
                double x = alignedStart(left, right, width);
                childBounds = new Bounds2(x, cursor, x + width, cursor + preferred.height());
                cursor += preferred.height() + spacing;
            }
            child.setBounds(childBounds);
        }
    }

    private double crossSize(double preferred, double available) {
        return crossAxisAlignment == CrossAxisAlignment.STRETCH
            ? available
            : Math.min(preferred, available);
    }

    private double alignedStart(double start, double end, double size) {
        return switch (crossAxisAlignment) {
            case START, STRETCH -> start;
            case CENTER -> start + (end - start - size) / 2.0;
            case END -> end - size;
        };
    }
}
