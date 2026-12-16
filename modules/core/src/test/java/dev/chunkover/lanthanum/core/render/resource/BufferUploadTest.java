package dev.chunkover.lanthanum.core.render.resource;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ReadOnlyBufferException;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class BufferUploadTest {
    @Test
    void copiesInputAndExposesReadOnlyBytes() {
        byte[] bytes = {1, 2, 3, 4};
        BufferUpload upload = new BufferUpload(
            RenderResourceId.parse("example:vertices"), 8, ByteBuffer.wrap(bytes)
        );
        bytes[0] = 99;

        assertTrue(upload.data().isReadOnly());
        assertEquals(1, upload.data().get(0));
        assertThrows(ReadOnlyBufferException.class, () -> upload.data().put(0, (byte) 0));
    }

    @Test
    void validatesTargetUsageAndRange() {
        BufferDescriptor descriptor = new BufferDescriptor(
            RenderResourceId.parse("example:vertices"), 16,
            Set.of(BufferUsage.VERTEX, BufferUsage.COPY_DESTINATION)
        );
        BufferUpload valid = new BufferUpload(descriptor.id(), 8, ByteBuffer.wrap(new byte[8]));
        assertDoesNotThrow(() -> valid.validateAgainst(descriptor));

        BufferUpload overflow = new BufferUpload(descriptor.id(), 12, ByteBuffer.wrap(new byte[8]));
        assertThrows(IllegalArgumentException.class, () -> overflow.validateAgainst(descriptor));

        BufferUpload wrappedOffset = new BufferUpload(
            descriptor.id(), Long.MAX_VALUE, ByteBuffer.wrap(new byte[] {1})
        );
        assertThrows(IllegalArgumentException.class, () -> wrappedOffset.validateAgainst(descriptor));

        BufferDescriptor immutable = new BufferDescriptor(
            RenderResourceId.parse("example:static"), 16, Set.of(BufferUsage.VERTEX)
        );
        BufferUpload wrongUsage = new BufferUpload(immutable.id(), 0, ByteBuffer.wrap(new byte[4]));
        assertThrows(IllegalArgumentException.class, () -> wrongUsage.validateAgainst(immutable));
    }

    @Test
    void rejectsEmptyDataAndNegativeOffset() {
        assertAll(
            () -> assertThrows(IllegalArgumentException.class, () -> new BufferUpload(
                RenderResourceId.parse("example:bad"), -1, ByteBuffer.wrap(new byte[] {1}))),
            () -> assertThrows(IllegalArgumentException.class, () -> new BufferUpload(
                RenderResourceId.parse("example:bad"), 0, ByteBuffer.allocate(0)))
        );
    }
}
