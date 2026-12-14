package dev.chunkover.lanthanum.core.ui.widget;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.ui.UiElement;
import dev.chunkover.lanthanum.core.ui.layout.Size2;
import dev.chunkover.lanthanum.core.ui.render.ColorRgba;
import dev.chunkover.lanthanum.core.ui.render.FillRectCommand;
import dev.chunkover.lanthanum.core.ui.render.StrokeRectCommand;
import dev.chunkover.lanthanum.core.ui.render.UiRenderCommand;

import java.util.List;
import java.util.Objects;

/** Basic rectangular panel visual with optional border. */
public final class UiPanel extends UiElement {
    private ColorRgba background;
    private double cornerRadius;
    private ColorRgba borderColor = ColorRgba.TRANSPARENT;
    private double borderThickness;

    public UiPanel(Size2 preferredSize, ColorRgba background, double cornerRadius) {
        setPreferredSize(Objects.requireNonNull(preferredSize, "preferredSize"));
        this.background = Objects.requireNonNull(background, "background");
        setCornerRadius(cornerRadius);
        setVisual(this::emit);
    }

    public UiPanel setBackground(ColorRgba background) {
        this.background = Objects.requireNonNull(background, "background");
        return this;
    }

    public UiPanel setCornerRadius(double cornerRadius) {
        if (!Double.isFinite(cornerRadius) || cornerRadius < 0.0) {
            throw new IllegalArgumentException("Corner radius must be finite and non-negative");
        }
        this.cornerRadius = cornerRadius;
        return this;
    }

    public UiPanel setBorder(ColorRgba color, double thickness) {
        this.borderColor = Objects.requireNonNull(color, "color");
        if (!Double.isFinite(thickness) || thickness < 0.0) {
            throw new IllegalArgumentException("Border thickness must be finite and non-negative");
        }
        this.borderThickness = thickness;
        return this;
    }

    private void emit(long elementId, Bounds2 bounds, java.util.function.Consumer<UiRenderCommand> output) {
        output.accept(new FillRectCommand(elementId, bounds, background, cornerRadius));
        if (borderThickness > 0.0 && borderColor.alpha() > 0.0) {
            output.accept(new StrokeRectCommand(
                elementId, bounds, borderColor, borderThickness, cornerRadius
            ));
        }
    }
}
