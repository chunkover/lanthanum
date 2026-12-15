package dev.chunkover.lanthanum.core.ui.widget;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.ui.layout.Size2;
import dev.chunkover.lanthanum.core.ui.render.ColorRgba;
import dev.chunkover.lanthanum.core.ui.render.FillRectCommand;
import dev.chunkover.lanthanum.core.ui.render.StrokeRectCommand;
import dev.chunkover.lanthanum.core.ui.render.UiPoint;
import dev.chunkover.lanthanum.core.ui.render.UiRenderCommand;
import dev.chunkover.lanthanum.core.ui.render.UiPathBuilder;
import dev.chunkover.lanthanum.core.ui.UiElement;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * A presentation-style callout: a card connected to an anchor point by a
 * tessellated line. The anchor is expressed in the same logical coordinate
 * space as the containing UI surface.
 *
 * <p>The connector is emitted as custom indexed geometry, so it follows the
 * same backend-neutral rendering path as other custom visuals.</p>
 */
public final class UiCallout extends UiElement {
    private final UiPoint anchor;
    private final ColorRgba background;
    private final ColorRgba borderColor;
    private final double borderThickness;
    private final double cornerRadius;
    private ColorRgba connectorColor;
    private double connectorThickness;

    private UiCallout(Builder builder) {
        setPreferredSize(new Size2(builder.bounds.width(), builder.bounds.height()));
        this.background = builder.background;
        this.borderColor = builder.borderColor;
        this.borderThickness = builder.borderThickness;
        this.cornerRadius = builder.cornerRadius;
        this.anchor = builder.anchor;
        this.connectorColor = builder.connectorColor;
        this.connectorThickness = builder.connectorThickness;
        setBounds(builder.bounds);

        setVisual(this::emitCallout);
        double innerWidth = Math.max(1.0, builder.bounds.width() - builder.padding * 2.0);
        double titleHeight = builder.title.isEmpty() ? 0.0 : builder.titleFontSize * 1.5;
        double descriptionY = builder.padding + titleHeight
            + (builder.title.isEmpty() || builder.description.isEmpty() ? 0.0 : builder.gap);
        if (!builder.title.isEmpty()) {
            UiText title = new UiText(builder.title,
                new Size2(innerWidth, Math.max(1.0, titleHeight)),
                builder.titleFontSize, builder.titleColor);
            title.setBounds(new Bounds2(builder.padding, builder.padding,
                builder.padding + innerWidth, builder.padding + titleHeight));
            addChild(title);
        }
        if (!builder.description.isEmpty()) {
            double descriptionHeight = Math.max(1.0,
                builder.bounds.height() - descriptionY - builder.padding);
            UiText description = new UiText(builder.description,
                new Size2(innerWidth, descriptionHeight),
                builder.descriptionFontSize, builder.descriptionColor);
            description.setBounds(new Bounds2(builder.padding, descriptionY,
                builder.padding + innerWidth, descriptionY + descriptionHeight));
            addChild(description);
        }
    }

    public UiPoint anchor() { return anchor; }

    public UiCallout setConnectorColor(ColorRgba color) {
        this.connectorColor = Objects.requireNonNull(color, "color");
        return this;
    }

    public UiCallout setConnectorThickness(double thickness) {
        if (!Double.isFinite(thickness) || thickness <= 0.0) {
            throw new IllegalArgumentException("Connector thickness must be finite and positive");
        }
        this.connectorThickness = thickness;
        return this;
    }

    private void emitCallout(long elementId, Bounds2 bounds, Consumer<UiRenderCommand> output) {
        UiPoint edge = nearestEdgePoint(bounds, anchor);
        if (!bounds.contains(anchor.x(), anchor.y())
            && Math.hypot(edge.x() - anchor.x(), edge.y() - anchor.y()) > 1.0e-6) {
            output.accept(UiPathBuilder.strokePolyline(elementId,
                List.of(anchor, edge), connectorThickness, connectorColor));
        }
        output.accept(new FillRectCommand(elementId, bounds, background, cornerRadius));
        if (borderThickness > 0.0 && borderColor.alpha() > 0.0) {
            output.accept(new StrokeRectCommand(elementId, bounds, borderColor,
                borderThickness, cornerRadius));
        }
    }

    private static UiPoint nearestEdgePoint(Bounds2 bounds, UiPoint point) {
        double x = Math.max(bounds.minX(), Math.min(bounds.maxX(), point.x()));
        double y = Math.max(bounds.minY(), Math.min(bounds.maxY(), point.y()));
        if (x != point.x() || y != point.y()) return new UiPoint(x, y);

        double left = point.x() - bounds.minX();
        double right = bounds.maxX() - point.x();
        double top = point.y() - bounds.minY();
        double bottom = bounds.maxY() - point.y();
        double min = Math.min(Math.min(left, right), Math.min(top, bottom));
        if (min == left) return new UiPoint(bounds.minX(), point.y());
        if (min == right) return new UiPoint(bounds.maxX(), point.y());
        if (min == top) return new UiPoint(point.x(), bounds.minY());
        return new UiPoint(point.x(), bounds.maxY());
    }

    public static Builder builder(Bounds2 bounds, UiPoint anchor) {
        return new Builder(bounds, anchor);
    }

    /**
     * Creates a callout whose card bounds are selected by the automatic placement solver.
     * The returned builder can be styled exactly like a callout with explicit bounds.
     */
    public static Builder builder(
        UiPoint anchor,
        Size2 cardSize,
        Bounds2 viewport,
        List<Bounds2> occupied,
        UiCalloutPlacement.Side preferredSide,
        double gap,
        double margin
    ) {
        UiCalloutPlacement.Placement placement = UiCalloutPlacement.place(
            anchor, cardSize, viewport, occupied, preferredSide, gap, margin);
        return new Builder(placement.bounds(), anchor);
    }

    public static final class Builder {
        private final Bounds2 bounds;
        private final UiPoint anchor;
        private String title = "";
        private String description = "";
        private ColorRgba background = new ColorRgba(0.08, 0.10, 0.14, 0.96);
        private ColorRgba borderColor = new ColorRgba(0.35, 0.72, 0.95, 1.0);
        private ColorRgba connectorColor = new ColorRgba(0.35, 0.72, 0.95, 1.0);
        private ColorRgba titleColor = ColorRgba.WHITE;
        private ColorRgba descriptionColor = new ColorRgba(0.82, 0.86, 0.91, 1.0);
        private double borderThickness = 1.0;
        private double connectorThickness = 1.5;
        private double cornerRadius = 6.0;
        private double padding = 10.0;
        private double gap = 4.0;
        private double titleFontSize = 14.0;
        private double descriptionFontSize = 10.0;

        private Builder(Bounds2 bounds, UiPoint anchor) {
            this.bounds = Objects.requireNonNull(bounds, "bounds");
            this.anchor = Objects.requireNonNull(anchor, "anchor");
            if (bounds.width() <= 0.0 || bounds.height() <= 0.0) {
                throw new IllegalArgumentException("Callout bounds must have positive dimensions");
            }
        }

        public Builder title(String title) { this.title = Objects.requireNonNull(title, "title"); return this; }
        public Builder description(String description) { this.description = Objects.requireNonNull(description, "description"); return this; }
        public Builder background(ColorRgba color) { this.background = Objects.requireNonNull(color, "color"); return this; }
        public Builder border(ColorRgba color, double thickness) {
            this.borderColor = Objects.requireNonNull(color, "color");
            if (!Double.isFinite(thickness) || thickness < 0.0) throw new IllegalArgumentException("Border thickness must be finite and non-negative");
            this.borderThickness = thickness;
            return this;
        }
        public Builder connector(ColorRgba color, double thickness) {
            this.connectorColor = Objects.requireNonNull(color, "color");
            if (!Double.isFinite(thickness) || thickness <= 0.0) throw new IllegalArgumentException("Connector thickness must be finite and positive");
            this.connectorThickness = thickness;
            return this;
        }
        public Builder cornerRadius(double radius) {
            if (!Double.isFinite(radius) || radius < 0.0) throw new IllegalArgumentException("Corner radius must be finite and non-negative");
            this.cornerRadius = radius;
            return this;
        }
        public Builder padding(double padding) {
            if (!Double.isFinite(padding) || padding < 0.0) throw new IllegalArgumentException("Padding must be finite and non-negative");
            this.padding = padding;
            return this;
        }
        public Builder gap(double gap) {
            if (!Double.isFinite(gap) || gap < 0.0) throw new IllegalArgumentException("Gap must be finite and non-negative");
            this.gap = gap;
            return this;
        }
        public Builder titleStyle(double fontSize, ColorRgba color) {
            if (!Double.isFinite(fontSize) || fontSize <= 0.0) throw new IllegalArgumentException("Title font size must be finite and positive");
            this.titleFontSize = fontSize;
            this.titleColor = Objects.requireNonNull(color, "color");
            return this;
        }
        public Builder descriptionStyle(double fontSize, ColorRgba color) {
            if (!Double.isFinite(fontSize) || fontSize <= 0.0) throw new IllegalArgumentException("Description font size must be finite and positive");
            this.descriptionFontSize = fontSize;
            this.descriptionColor = Objects.requireNonNull(color, "color");
            return this;
        }
        public UiCallout build() { return new UiCallout(this); }
    }
}
