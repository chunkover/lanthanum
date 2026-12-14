package dev.chunkover.lanthanum.core.ui.widget;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.ui.UiElement;
import dev.chunkover.lanthanum.core.ui.event.UiEventType;
import dev.chunkover.lanthanum.core.ui.layout.Size2;
import dev.chunkover.lanthanum.core.ui.render.ColorRgba;
import dev.chunkover.lanthanum.core.ui.render.FillRectCommand;
import dev.chunkover.lanthanum.core.ui.render.TextAlignment;
import dev.chunkover.lanthanum.core.ui.render.TextCommand;
import dev.chunkover.lanthanum.core.ui.render.UiRenderCommand;

import java.util.List;
import java.util.Objects;

/** Minimal focusable button with a click callback and backend-neutral visuals. */
public final class UiButton extends UiElement {
    private String label;
    private ColorRgba background = new ColorRgba(0.16, 0.28, 0.46, 1);
    private ColorRgba foreground = ColorRgba.WHITE;
    private double fontSize = 14.0;
    private double cornerRadius = 5.0;
    private Runnable onClick = () -> {};

    public UiButton(String label, Size2 preferredSize) {
        this.label = Objects.requireNonNull(label, "label");
        setPreferredSize(Objects.requireNonNull(preferredSize, "preferredSize"));
        setFocusable(true);
        setVisual(this::emit);
        addEventListener(UiEventType.CLICK, false, event -> onClick.run());
    }

    public String label() { return label; }

    public UiButton setLabel(String label) {
        this.label = Objects.requireNonNull(label, "label");
        return this;
    }

    public UiButton setBackground(ColorRgba background) {
        this.background = Objects.requireNonNull(background, "background");
        return this;
    }

    public UiButton setForeground(ColorRgba foreground) {
        this.foreground = Objects.requireNonNull(foreground, "foreground");
        return this;
    }

    public UiButton setFontSize(double fontSize) {
        if (!Double.isFinite(fontSize) || fontSize <= 0.0) {
            throw new IllegalArgumentException("Font size must be finite and positive");
        }
        this.fontSize = fontSize;
        return this;
    }

    public UiButton setCornerRadius(double cornerRadius) {
        if (!Double.isFinite(cornerRadius) || cornerRadius < 0.0) {
            throw new IllegalArgumentException("Corner radius must be finite and non-negative");
        }
        this.cornerRadius = cornerRadius;
        return this;
    }

    public UiButton setOnClick(Runnable onClick) {
        this.onClick = Objects.requireNonNull(onClick, "onClick");
        return this;
    }

    private void emit(long elementId, Bounds2 bounds, java.util.function.Consumer<UiRenderCommand> output) {
        output.accept(new FillRectCommand(elementId, bounds, background, cornerRadius));
        output.accept(new TextCommand(
            elementId, bounds, label, fontSize, foreground, TextAlignment.CENTER
        ));
    }
}
