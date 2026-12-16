package dev.chunkover.lanthanum.core.render.resource;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RenderResourceDeltaTest {
    @Test
    void classifiesAddedUpdatedAndRemovedResourcesDeterministically() {
        TextureDescriptor oldTexture = texture("example:updated", 64, 64);
        TextureDescriptor removedTexture = texture("example:removed", 16, 16);
        TextureDescriptor updatedTexture = texture("example:updated", 128, 64);
        TextureDescriptor addedTexture = texture("example:added", 32, 32);

        var previous = new RenderResourceCatalog.Snapshot(
            4, List.of(oldTexture, removedTexture)
        );
        var current = new RenderResourceCatalog.Snapshot(
            7, List.of(updatedTexture, addedTexture)
        );

        RenderResourceDelta delta = RenderResourceDelta.between(previous, current);

        assertEquals(4, delta.fromRevision());
        assertEquals(7, delta.toRevision());
        assertEquals(List.of(addedTexture), delta.added());
        assertEquals(1, delta.updated().size());
        assertSame(oldTexture, delta.updated().getFirst().previous());
        assertSame(updatedTexture, delta.updated().getFirst().current());
        assertEquals(List.of(removedTexture), delta.removed());
        assertFalse(delta.isEmpty());
    }

    @Test
    void identicalDeclarationsProduceEmptyDeltaEvenAcrossRevisions() {
        TextureDescriptor texture = texture("example:stable", 64, 64);

        RenderResourceDelta delta = RenderResourceDelta.between(
            new RenderResourceCatalog.Snapshot(2, List.of(texture)),
            new RenderResourceCatalog.Snapshot(9, List.of(texture))
        );

        assertTrue(delta.isEmpty());
        assertEquals(2, delta.fromRevision());
        assertEquals(9, delta.toRevision());
    }

    @Test
    void sameIdWithDifferentDescriptorTypeIsAnUpdate() {
        RenderResourceId id = RenderResourceId.parse("example:shared");
        TextureDescriptor texture = texture("example:shared", 64, 64);
        ShaderDescriptor shader = new ShaderDescriptor(
            id, RenderResourceId.parse("example:source"),
            ShaderDescriptor.Stage.FRAGMENT, "main", java.util.Map.of()
        );

        RenderResourceDelta delta = RenderResourceDelta.between(
            new RenderResourceCatalog.Snapshot(1, List.of(texture)),
            new RenderResourceCatalog.Snapshot(2, List.of(shader))
        );

        assertTrue(delta.added().isEmpty());
        assertEquals(1, delta.updated().size());
        assertSame(texture, delta.updated().getFirst().previous());
        assertSame(shader, delta.updated().getFirst().current());
        assertTrue(delta.removed().isEmpty());
    }

    @Test
    void rejectsUpdatesThatChangeResourceIdentity() {
        assertThrows(IllegalArgumentException.class, () -> new RenderResourceDelta.Updated(
            texture("example:first", 16, 16),
            texture("example:second", 16, 16)
        ));
    }

    private static TextureDescriptor texture(String id, int width, int height) {
        return new TextureDescriptor(
            RenderResourceId.parse(id), width, height, TextureFormat.RGBA8,
            TextureSampling.LINEAR_CLAMP, false
        );
    }
}
