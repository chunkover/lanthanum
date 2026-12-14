package dev.chunkover.lanthanum.core.ui.widget;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.ui.UiElement;
import dev.chunkover.lanthanum.core.ui.layout.Size2;
import dev.chunkover.lanthanum.core.ui.render.ColorRgba;
import dev.chunkover.lanthanum.core.ui.render.ImageCommand;
import dev.chunkover.lanthanum.core.ui.render.UiRenderCommand;

import java.util.List;
import java.util.Objects;

/**
 * Image component referencing a renderer-resolved resource identifier.
 *
 * The core never loads texture data. A platform renderer resolves the
 * resource identifier and decides filtering, atlas, and GPU lifetime policy.
 */
public final class UiImage extends UiElement {
    private String resourceId;
    private ColorRgba tint = ColorRgba.WHITE;

    public UiImage(String resourceId, Size2 preferredSize) {
        this.resourceId = requireResourceId(resourceId);
        setPreferredSize(Objects.requireNonNull(preferredSize, "preferredSize"));
        setVisual(this::emit);
    }

    public String resourceId() {
        return resourceId;
    }

    public UiImage setResourceId(String resourceId) {
        this.resourceId = requireResourceId(resourceId);
        return this;
    }

    public ColorRgba tint() {
        return tint;
    }

    public UiImage setTint(ColorRgba tint) {
        this.tint = Objects.requireNonNull(tint, "tint");
        return this;
    }

    private void emit(long elementId, Bounds2 bounds, java.util.function.Consumer<UiRenderCommand> output) {
        output.accept(new ImageCommand(elementId, bounds, resourceId, tint));
    }

    private static String requireResourceId(String resourceId) {
        Objects.requireNonNull(resourceId, "resourceId");
        if (resourceId.isBlank()) {
            throw new IllegalArgumentException("Resource ID must not be blank");
        }
        return resourceId;
    }
}
