package dev.chunkover.lanthanum.core.ui.render;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceId;
import java.util.Objects;

/** Backend-neutral textured-rectangle request with no native GPU handle. */
public record ImageCommand(long elementId, Bounds2 bounds, RenderResourceId resourceId,
                           TextureRegion region, ColorRgba tint) implements UiRenderCommand {
    public ImageCommand {
        if (elementId <= 0) throw new IllegalArgumentException("Element ID must be positive");
        Objects.requireNonNull(bounds, "bounds");
        Objects.requireNonNull(resourceId, "resourceId");
        Objects.requireNonNull(region, "region");
        Objects.requireNonNull(tint, "tint");
    }

    public ImageCommand(long elementId, Bounds2 bounds, String resourceId, ColorRgba tint) {
        this(elementId, bounds, RenderResourceId.parse(resourceId), TextureRegion.FULL, tint);
    }
}
