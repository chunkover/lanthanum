package dev.chunkover.lanthanum.core.render.resource;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RenderResourceIdTest {
    @Test
    void parsesAndFormatsNamespacedIds() {
        RenderResourceId id = RenderResourceId.parse("example:ui/panel");

        assertEquals("example", id.namespace());
        assertEquals("ui/panel", id.path());
        assertEquals("example:ui/panel", id.toString());
    }

    @Test
    void rejectsMalformedIdsAndTraversalPaths() {
        assertAll(
            () -> assertThrows(IllegalArgumentException.class, () -> RenderResourceId.parse("ui/panel")),
            () -> assertThrows(IllegalArgumentException.class, () -> RenderResourceId.parse("example:../secret")),
            () -> assertThrows(IllegalArgumentException.class, () -> RenderResourceId.parse("example:/absolute")),
            () -> assertThrows(IllegalArgumentException.class, () -> RenderResourceId.parse("example:a//b"))
        );
    }
}
