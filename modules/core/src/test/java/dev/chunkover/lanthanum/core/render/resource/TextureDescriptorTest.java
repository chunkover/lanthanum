package dev.chunkover.lanthanum.core.render.resource;

import org.junit.jupiter.api.Test;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class TextureDescriptorTest {
    @Test
    void describesTextureWithoutOwningBackendObjects() {
        TextureDescriptor descriptor = new TextureDescriptor(
            RenderResourceId.parse("example:surface/color"), 1024, 512,
            TextureFormat.RGBA8, TextureSampling.LINEAR_CLAMP, true
        );
        assertEquals(1024, descriptor.width());
        assertEquals(512, descriptor.height());
        assertFalse(descriptor.isDepthTexture());
        assertTrue(descriptor.mipmapped());
        assertTrue(descriptor.hasUsage(TextureUsage.SAMPLED));
        assertTrue(descriptor.hasUsage(TextureUsage.COPY_DESTINATION));
        assertFalse(descriptor.hasUsage(TextureUsage.RENDER_ATTACHMENT));
    }

    @Test
    void allowsExplicitColorRenderTargetUsage() {
        TextureDescriptor descriptor = new TextureDescriptor(
            RenderResourceId.parse("example:surface/target"), 800, 600,
            TextureFormat.RGBA16_FLOAT, TextureSampling.LINEAR_CLAMP, false,
            Set.of(TextureUsage.SAMPLED, TextureUsage.RENDER_ATTACHMENT)
        );
        assertTrue(descriptor.hasUsage(TextureUsage.RENDER_ATTACHMENT));
        assertFalse(descriptor.hasUsage(TextureUsage.COPY_DESTINATION));
    }

    @Test
    void rejectsInvalidDimensionsDepthMipmapsAndEmptyUsage() {
        assertAll(
            () -> assertThrows(IllegalArgumentException.class, () -> new TextureDescriptor(
                RenderResourceId.parse("example:zero"), 0, 16, TextureFormat.RGBA8,
                TextureSampling.LINEAR_CLAMP, false)),
            () -> assertThrows(IllegalArgumentException.class, () -> new TextureDescriptor(
                RenderResourceId.parse("example:depth"), 16, 16, TextureFormat.DEPTH32_FLOAT,
                TextureSampling.LINEAR_CLAMP, true)),
            () -> assertThrows(IllegalArgumentException.class, () -> new TextureDescriptor(
                RenderResourceId.parse("example:unused"), 16, 16, TextureFormat.RGBA8,
                TextureSampling.LINEAR_CLAMP, false, Set.of()))
        );
    }
}
