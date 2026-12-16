package dev.chunkover.lanthanum.core.render.resource;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TextureDescriptorTest {
    @Test
    void describesTextureWithoutOwningBackendObjects() {
        TextureDescriptor descriptor = new TextureDescriptor(
            RenderResourceId.parse("example:surface/color"),
            1024,
            512,
            TextureFormat.RGBA8,
            TextureSampling.LINEAR_CLAMP,
            true
        );

        assertEquals(1024, descriptor.width());
        assertEquals(512, descriptor.height());
        assertFalse(descriptor.isDepthTexture());
        assertTrue(descriptor.mipmapped());
    }

    @Test
    void rejectsInvalidDimensionsAndDepthMipmaps() {
        assertAll(
            () -> assertThrows(IllegalArgumentException.class, () -> new TextureDescriptor(
                RenderResourceId.parse("example:zero"), 0, 16, TextureFormat.RGBA8,
                TextureSampling.LINEAR_CLAMP, false)),
            () -> assertThrows(IllegalArgumentException.class, () -> new TextureDescriptor(
                RenderResourceId.parse("example:depth"), 16, 16, TextureFormat.DEPTH32_FLOAT,
                TextureSampling.LINEAR_CLAMP, true))
        );
    }
}
