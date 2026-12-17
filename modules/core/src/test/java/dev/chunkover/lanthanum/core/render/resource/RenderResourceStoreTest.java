package dev.chunkover.lanthanum.core.render.resource;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class RenderResourceStoreTest {
    @Test
    void realizesAddsReusesUnchangedEntriesAndRetiresRemovedEntries() {
        List<String> retired = new ArrayList<>();
        AtomicInteger creations = new AtomicInteger();
        var store = new RenderResourceStore<TestResource>(descriptor -> {
            creations.incrementAndGet();
            return new TestResource(descriptor.id().toString(), retired);
        });
        var first = texture("example:first", 32);
        var stable = texture("example:stable", 64);

        var initial = store.reconcile(new RenderResourceCatalog.Snapshot(1, List.of(first, stable)));
        TestResource stableHandle = store.find(stable.id()).orElseThrow();
        assertEquals(2, initial.added());
        assertEquals(2, creations.get());

        var changed = texture("example:first", 128);
        var added = texture("example:added", 16);
        var result = store.reconcile(new RenderResourceCatalog.Snapshot(2, List.of(stable, changed, added)));

        assertEquals(1, result.updated());
        assertEquals(1, result.added());
        assertEquals(0, result.removed());
        assertSame(stableHandle, store.find(stable.id()).orElseThrow());
        assertEquals(List.of("example:first"), retired);
        assertEquals(4, creations.get());
        store.close();
        assertTrue(retired.containsAll(List.of("example:first", "example:added", "example:stable")));
    }

    @Test
    void realizationFailureLeavesThePreviouslyCommittedStoreIntact() {
        List<String> retired = new ArrayList<>();
        var store = new RenderResourceStore<TestResource>(descriptor -> {
            if (descriptor.id().equals(RenderResourceId.parse("example:broken"))) {
                throw new IllegalStateException("synthetic failure");
            }
            return new TestResource(descriptor.id().toString(), retired);
        });
        var original = texture("example:original", 32);
        store.reconcile(new RenderResourceCatalog.Snapshot(1, List.of(original)));
        TestResource originalHandle = store.find(original.id()).orElseThrow();

        var failure = assertThrows(RenderResourceStore.ResourceRealizationException.class,
            () -> store.reconcile(new RenderResourceCatalog.Snapshot(2, List.of(
                texture("example:staged", 16), texture("example:broken", 8)
            ))));

        assertInstanceOf(IllegalStateException.class, failure.getCause());
        assertSame(originalHandle, store.find(original.id()).orElseThrow());
        assertEquals(1, store.size());
        assertEquals(List.of("example:staged"), retired);
        assertEquals(1, store.revision());
        store.close();
    }

    @Test
    void unchangedDeclarationsAdvanceRevisionWithoutRecreatingResources() {
        AtomicInteger creations = new AtomicInteger();
        var store = new RenderResourceStore<TestResource>(descriptor -> {
            creations.incrementAndGet();
            return new TestResource(descriptor.id().toString(), new ArrayList<>());
        });
        var texture = texture("example:stable", 32);

        store.reconcile(new RenderResourceCatalog.Snapshot(3, List.of(texture)));
        var result = store.reconcile(new RenderResourceCatalog.Snapshot(8, List.of(texture)));

        assertFalse(result.changed());
        assertEquals(8, store.revision());
        assertEquals(1, creations.get());
        store.close();
    }

    @Test
    void retirementFailureDoesNotRollBackTheNewlyCommittedSnapshot() {
        var store = new RenderResourceStore<TestResource>(descriptor ->
            new TestResource(descriptor.id().toString(), new ArrayList<>()) {
                @Override public void close() throws Exception {
                    if (id.equals("example:old")) throw new Exception("retirement failed");
                    super.close();
                }
            });
        var old = texture("example:old", 32);
        store.reconcile(new RenderResourceCatalog.Snapshot(1, List.of(old)));

        assertThrows(RenderResourceStore.ResourceRetirementException.class,
            () -> store.reconcile(new RenderResourceCatalog.Snapshot(2,
                List.of(texture("example:new", 64)))));
        assertTrue(store.find(RenderResourceId.parse("example:new")).isPresent());
        assertEquals(2, store.revision());
        store.close();
    }

    @Test
    void versionedLookupChangesGenerationOnlyWhenTheRealizationChanges() {
        var store = new RenderResourceStore<TestResource>(descriptor ->
            new TestResource(descriptor.id().toString(), new ArrayList<>()));
        var declaration = texture("example:versioned", 16);
        store.reconcile(new RenderResourceCatalog.Snapshot(1, List.of(declaration)));
        var first = store.findVersioned(declaration.id()).orElseThrow();
        var unchanged = store.findVersioned(declaration.id()).orElseThrow();
        assertEquals(first.generation(), unchanged.generation());
        assertSame(first.resource(), unchanged.resource());

        store.reconcile(new RenderResourceCatalog.Snapshot(2, List.of(texture("example:versioned", 32))));
        var replacement = store.findVersioned(declaration.id()).orElseThrow();
        assertTrue(replacement.generation() > first.generation());
        assertNotSame(first.resource(), replacement.resource());

        store.abandonAll();
        store.reconcile(new RenderResourceCatalog.Snapshot(3, List.of(texture("example:versioned", 32))));
        var recreated = store.findVersioned(declaration.id()).orElseThrow();
        assertTrue(recreated.generation() > replacement.generation());
        store.close();
    }

    @Test
    void abandonAllDropsLostDeviceHandlesWithoutRetiringThemAndAllowsRecreation() {
        List<String> retired = new ArrayList<>();
        AtomicInteger creations = new AtomicInteger();
        var store = new RenderResourceStore<TestResource>(descriptor -> {
            creations.incrementAndGet();
            return new TestResource(descriptor.id().toString(), retired);
        });
        var declaration = texture("example:survivor", 32);
        store.reconcile(new RenderResourceCatalog.Snapshot(4, List.of(declaration)));
        TestResource oldHandle = store.find(declaration.id()).orElseThrow();
        List<TestResource> abandoned = store.abandonAll();
        assertEquals(List.of(oldHandle), abandoned);
        assertTrue(retired.isEmpty());
        assertEquals(0, store.size());
        assertEquals(0, store.revision());
        store.reconcile(new RenderResourceCatalog.Snapshot(5, List.of(declaration)));
        assertNotSame(oldHandle, store.find(declaration.id()).orElseThrow());
        assertEquals(2, creations.get());
        store.close();
        assertEquals(List.of("example:survivor"), retired);
    }

    @Test
    void closeIsIdempotentAndDisablesFurtherUse() {
        var store = new RenderResourceStore<TestResource>(descriptor ->
            new TestResource(descriptor.id().toString(), new ArrayList<>()));
        store.reconcile(new RenderResourceCatalog.Snapshot(1, List.of(texture("example:one", 8))));

        assertDoesNotThrow(store::close);
        assertDoesNotThrow(store::close);
        assertThrows(IllegalStateException.class, store::size);
    }

    private static TextureDescriptor texture(String id, int size) {
        return new TextureDescriptor(RenderResourceId.parse(id), size, size,
            TextureFormat.RGBA8, TextureSampling.LINEAR_CLAMP, false);
    }

    private static class TestResource implements AutoCloseable {
        final String id;
        final List<String> retired;

        TestResource(String id, List<String> retired) {
            this.id = id;
            this.retired = retired;
        }

        @Override public void close() throws Exception {
            retired.add(id);
        }
    }
}
