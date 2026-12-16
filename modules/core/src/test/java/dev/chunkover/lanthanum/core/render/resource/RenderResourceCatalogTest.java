package dev.chunkover.lanthanum.core.render.resource;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RenderResourceCatalogTest {
    @Test
    void registersFindsAndSnapshotsDescriptorsInOrder() {
        RenderResourceCatalog catalog = new RenderResourceCatalog();
        TextureDescriptor first = texture("example:first");
        TextureDescriptor second = texture("example:second");

        catalog.register(first);
        catalog.register(second);

        RenderResourceCatalog.Snapshot snapshot = catalog.snapshot();
        assertEquals(2, snapshot.size());
        assertSame(first, snapshot.descriptors().get(0));
        assertSame(second, snapshot.descriptors().get(1));
        assertSame(second, snapshot.find(second.id()).orElseThrow());
    }

    @Test
    void rejectsDuplicateIdsUntilRegistrationIsClosed() {
        RenderResourceCatalog catalog = new RenderResourceCatalog();
        TextureDescriptor original = texture("example:shared");
        TextureDescriptor replacement = texture("example:shared");
        RenderResourceCatalog.Registration registration = catalog.register(original);

        assertThrows(IllegalStateException.class, () -> catalog.register(replacement));
        registration.close();
        registration.close();

        catalog.register(replacement);
        assertSame(replacement, catalog.find(replacement.id()).orElseThrow());
    }

    @Test
    void snapshotsRemainStableAfterCatalogChanges() {
        RenderResourceCatalog catalog = new RenderResourceCatalog();
        RenderResourceCatalog.Registration registration = catalog.register(texture("example:temporary"));
        RenderResourceCatalog.Snapshot snapshot = catalog.snapshot();

        registration.close();

        assertEquals(1, snapshot.size());
        assertEquals(0, catalog.snapshot().size());
    }

    private static TextureDescriptor texture(String id) {
        return new TextureDescriptor(
            RenderResourceId.parse(id), 64, 64, TextureFormat.RGBA8,
            TextureSampling.LINEAR_CLAMP, false
        );
    }
}
