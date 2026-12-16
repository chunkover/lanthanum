package dev.chunkover.lanthanum.core.ui.widget;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceId;
import dev.chunkover.lanthanum.core.ui.UiElement;
import dev.chunkover.lanthanum.core.ui.layout.Size2;
import dev.chunkover.lanthanum.core.ui.render.ColorRgba;
import dev.chunkover.lanthanum.core.ui.render.ImageCommand;
import dev.chunkover.lanthanum.core.ui.render.TextureRegion;
import dev.chunkover.lanthanum.core.ui.render.UiRenderCommand;
import java.util.Objects;

/** Image component referencing a renderer-resolved resource identifier. */
public final class UiImage extends UiElement {
    private RenderResourceId resourceId;
    private TextureRegion region = TextureRegion.FULL;
    private ColorRgba tint = ColorRgba.WHITE;

    public UiImage(String resourceId, Size2 preferredSize) {
        this(RenderResourceId.parse(resourceId), preferredSize);
    }

    public UiImage(RenderResourceId resourceId, Size2 preferredSize) {
        this.resourceId = Objects.requireNonNull(resourceId, "resourceId");
        setPreferredSize(Objects.requireNonNull(preferredSize, "preferredSize"));
        setVisual(this::emit);
    }

    public String resourceId() { return resourceId.toString(); }
    public RenderResourceId renderResourceId() { return resourceId; }

    public UiImage setResourceId(String resourceId) {
        this.resourceId = RenderResourceId.parse(resourceId);
        return this;
    }

    public UiImage setResourceId(RenderResourceId resourceId) {
        this.resourceId = Objects.requireNonNull(resourceId, "resourceId");
        return this;
    }

    public TextureRegion region() { return region; }

    public UiImage setRegion(TextureRegion region) {
        this.region = Objects.requireNonNull(region, "region");
        return this;
    }

    public ColorRgba tint() { return tint; }

    public UiImage setTint(ColorRgba tint) {
        this.tint = Objects.requireNonNull(tint, "tint");
        return this;
    }

    private void emit(long elementId, Bounds2 bounds, java.util.function.Consumer<UiRenderCommand> output) {
        output.accept(new ImageCommand(elementId, bounds, resourceId, region, tint));
    }
}
