package dev.chunkover.lanthanum.core.render.resource;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class BufferDescriptorTest {
    @Test
    void declaresMultipleBufferRoles() {
        BufferDescriptor descriptor = new BufferDescriptor(
            RenderResourceId.parse("example:mesh/vertices"),
            4096,
            Set.of(BufferUsage.VERTEX, BufferUsage.COPY_DESTINATION)
        );

        assertEquals(4096, descriptor.sizeBytes());
        assertTrue(descriptor.hasUsage(BufferUsage.VERTEX));
        assertTrue(descriptor.hasUsage(BufferUsage.COPY_DESTINATION));
        assertFalse(descriptor.hasUsage(BufferUsage.INDEX));
    }

    @Test
    void rejectsInvalidSizeAndEmptyUsage() {
        assertAll(
            () -> assertThrows(IllegalArgumentException.class, () -> new BufferDescriptor(
                RenderResourceId.parse("example:empty"), 0, Set.of(BufferUsage.VERTEX))),
            () -> assertThrows(IllegalArgumentException.class, () -> new BufferDescriptor(
                RenderResourceId.parse("example:unused"), 16, Set.of()))
        );
    }
}
