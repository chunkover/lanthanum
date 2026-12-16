package dev.chunkover.lanthanum.core.ui.render;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceId;
import dev.chunkover.lanthanum.core.ui.widget.UiImage;
import dev.chunkover.lanthanum.core.ui.layout.Size2;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class UiImageTest {
    @Test void emitsTypedResourceAndTintAsBackendNeutralImageCommand() {
        UiImage image = new UiImage("lanthanum:textures/gui/icon.png", new Size2(32, 32));
        image.setBounds(new Bounds2(4, 8, 36, 40));
        ColorRgba tint = new ColorRgba(0.5, 0.75, 1, 0.8);
        image.setTint(tint);
        ImageCommand command = (ImageCommand) new UiRenderExtractor().extract(image).commands().get(0);
        assertEquals(RenderResourceId.parse("lanthanum:textures/gui/icon.png"), command.resourceId());
        assertEquals(TextureRegion.FULL, command.region());
        assertEquals(tint, command.tint());
        assertEquals(new Bounds2(0, 0, 32, 32), command.bounds());
        image.close();
    }

    @Test void supportsTextureSubregions() {
        TextureRegion region = new TextureRegion(0.25, 0.5, 0.75, 1.0);
        UiImage image = new UiImage("lanthanum:textures/gui/atlas.png", new Size2(16, 16)).setRegion(region);
        ImageCommand command = assertInstanceOf(ImageCommand.class,
            new UiRenderExtractor().extract(image).commands().get(0));
        assertEquals(region, command.region());
        image.close();
    }

    @Test void acceptsTypedIdsAndRejectsInvalidIds() {
        UiImage image = new UiImage(RenderResourceId.parse("example:icon"), new Size2(16, 16));
        assertEquals("example:icon", image.resourceId());
        assertThrows(IllegalArgumentException.class, () -> new UiImage("not-a-resource-id", new Size2(16, 16)));
        image.close();
    }
}
