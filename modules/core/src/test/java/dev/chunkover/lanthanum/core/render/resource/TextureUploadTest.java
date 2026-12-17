package dev.chunkover.lanthanum.core.render.resource;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;

import static org.junit.jupiter.api.Assertions.*;

class TextureUploadTest {
    @Test
    void copiesPixelBytesAndExposesOnlyReadOnlyViews() {
        byte[] source = {1, 2, 3, 4, 5, 6, 7, 8};
        TextureUpload upload = new TextureUpload(
            RenderResourceId.parse("example:atlas"),
            0, 2, 3, 2, 1, TextureFormat.RGBA8, 8,
            ByteBuffer.wrap(source)
        );

        source[0] = 99;
        ByteBuffer first = upload.pixelBytes();
        assertTrue(first.isReadOnly());
        assertEquals(1, first.get(0));
        assertThrows(java.nio.ReadOnlyBufferException.class, () -> first.put(0, (byte) 0));
        assertEquals(1, upload.pixelBytes().get(0));
    }

    @Test
    void supportsExplicitRowPadding() {
        TextureUpload upload = new TextureUpload(
            RenderResourceId.parse("example:mask"),
            1, 0, 0, 2, 2, TextureFormat.R8, 4,
            ByteBuffer.wrap(new byte[] {1, 2, 0, 0, 3, 4})
        );

        assertEquals(4, upload.rowStrideBytes());
        assertEquals(6, upload.pixelBytes().remaining());
    }

    @Test
    void validatesUploadAgainstTextureAndMipDimensions() {
        TextureDescriptor descriptor = new TextureDescriptor(
            RenderResourceId.parse("example:color"), 8, 4, TextureFormat.RGBA8,
            TextureSampling.LINEAR_CLAMP, true
        );
        TextureUpload valid = new TextureUpload(
            descriptor.id(), 1, 0, 0, 4, 2, TextureFormat.RGBA8, 16,
            ByteBuffer.wrap(new byte[32])
        );
        assertDoesNotThrow(() -> valid.validateAgainst(descriptor));

        TextureUpload outsideMip = new TextureUpload(
            descriptor.id(), 1, 3, 0, 2, 1, TextureFormat.RGBA8, 8,
            ByteBuffer.wrap(new byte[8])
        );
        TextureUpload wrongFormat = new TextureUpload(
            descriptor.id(), 0, 0, 0, 1, 1, TextureFormat.R8, 1,
            ByteBuffer.wrap(new byte[1])
        );
        assertThrows(IllegalArgumentException.class, () -> outsideMip.validateAgainst(descriptor));
        assertThrows(IllegalArgumentException.class, () -> wrongFormat.validateAgainst(descriptor));
    }

    @Test
    void compactsRepeatedExactRectangleWritesButKeepsPartialOverlaps() {
        RenderResourceId id = RenderResourceId.parse("example:atlas");
        java.util.List<TextureUpload> journal = new java.util.ArrayList<>();
        TextureUpload first = new TextureUpload(id, 0, 0, 0, 2, 1,
            TextureFormat.R8, 2, ByteBuffer.wrap(new byte[] {1, 2}));
        TextureUpload partial = new TextureUpload(id, 0, 1, 0, 2, 1,
            TextureFormat.R8, 2, ByteBuffer.wrap(new byte[] {3, 4}));
        TextureUpload replacement = new TextureUpload(id, 0, 0, 0, 2, 1,
            TextureFormat.R8, 2, ByteBuffer.wrap(new byte[] {8, 9}));
        TextureUpload.appendCompacted(journal, first);
        TextureUpload.appendCompacted(journal, partial);
        TextureUpload.appendCompacted(journal, replacement);

        assertEquals(2, journal.size());
        assertSame(partial, journal.get(0));
        assertSame(replacement, journal.get(1));
        assertThrows(IllegalArgumentException.class, () -> TextureUpload.appendCompacted(
            journal, new TextureUpload(RenderResourceId.parse("example:other"), 0, 0, 0, 1, 1,
                TextureFormat.R8, 1, ByteBuffer.wrap(new byte[] {1}))));
    }

    @Test
    void rejectsMalformedRangesAndByteLayouts() {
        assertAll(
            () -> assertThrows(IllegalArgumentException.class, () -> new TextureUpload(
                RenderResourceId.parse("example:bad"), -1, 0, 0, 1, 1,
                TextureFormat.R8, 1, ByteBuffer.wrap(new byte[] {1}))),
            () -> assertThrows(IllegalArgumentException.class, () -> new TextureUpload(
                RenderResourceId.parse("example:bad"), 0, -1, 0, 1, 1,
                TextureFormat.R8, 1, ByteBuffer.wrap(new byte[] {1}))),
            () -> assertThrows(IllegalArgumentException.class, () -> new TextureUpload(
                RenderResourceId.parse("example:bad"), 0, 0, 0, 2, 1,
                TextureFormat.RGBA8, 4, ByteBuffer.wrap(new byte[4]))),
            () -> assertThrows(IllegalArgumentException.class, () -> new TextureUpload(
                RenderResourceId.parse("example:bad"), 0, 0, 0, 1, 2,
                TextureFormat.R8, 1, ByteBuffer.wrap(new byte[1])))
        );
    }
}
