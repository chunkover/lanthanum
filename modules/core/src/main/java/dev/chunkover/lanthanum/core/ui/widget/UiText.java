package dev.chunkover.lanthanum.core.ui.widget;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.ui.UiElement;
import dev.chunkover.lanthanum.core.ui.layout.Size2;
import dev.chunkover.lanthanum.core.ui.render.ColorRgba;
import dev.chunkover.lanthanum.core.ui.render.TextAlignment;
import dev.chunkover.lanthanum.core.ui.render.TextCommand;
import dev.chunkover.lanthanum.core.ui.render.UiRenderCommand;

import java.util.List;
import java.util.Objects;

/** Text component whose glyph rasterization is delegated to a renderer backend. */
public final class UiText extends UiElement {
    private String text;
    private double fontSize;
    private ColorRgba color;
    private TextAlignment alignment;

    public UiText(String text, Size2 preferredSize, double fontSize, ColorRgba color) {
        this.text = Objects.requireNonNull(text, "text");
        setPreferredSize(Objects.requireNonNull(preferredSize, "preferredSize"));
        setFontSize(fontSize);
        this.color = Objects.requireNonNull(color, "color");
        this.alignment = TextAlignment.START;
        setVisual(this::emit);
    }

    public String text() { return text; }

    public UiText setText(String text) {
        this.text = Objects.requireNonNull(text, "text");
        return this;
    }

    public UiText setFontSize(double fontSize) {
        if (!Double.isFinite(fontSize) || fontSize <= 0.0) {
            throw new IllegalArgumentException("Font size must be finite and positive");
        }
        this.fontSize = fontSize;
        return this;
    }

    public UiText setColor(ColorRgba color) {
        this.color = Objects.requireNonNull(color, "color");
        return this;
    }

    public UiText setAlignment(TextAlignment alignment) {
        this.alignment = Objects.requireNonNull(alignment, "alignment");
        return this;
    }

    private void emit(long elementId, Bounds2 bounds, java.util.function.Consumer<UiRenderCommand> output) {
        output.accept(new TextCommand(elementId, bounds, text, fontSize, color, alignment));
    }
}
