package dev.chunkover.lanthanum.core.render.resource;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Owns realized resources for one rendering backend and reconciles them with
 * immutable catalog snapshots.
 *
 * <p>The caller supplies the native realization/retirement strategy. This
 * class deliberately knows nothing about Minecraft or a graphics API. Call
 * {@link #reconcile(RenderResourceCatalog.Snapshot)} only on the thread
 * required by that backend (normally the render thread).</p>
 *
 * @param <R> backend-owned realized resource type
 */
public final class RenderResourceStore<R extends AutoCloseable> implements AutoCloseable {
    private final ResourceRealizer<R> realizer;
    private final Map<RenderResourceId, Entry<R>> resources = new LinkedHashMap<>();
    private long revision = -1;
    private long nextGeneration = 1;
    private boolean closed;

    public RenderResourceStore(ResourceRealizer<R> realizer) {
        this.realizer = Objects.requireNonNull(realizer, "realizer");
    }

    /**
     * Realizes additions and replacements before changing the live store.
     * If realization fails, newly-created resources are retired and the old
     * store remains intact. Removed/replaced resources are retired only after
     * the new map has been committed.
     */
    public synchronized ReconcileResult reconcile(RenderResourceCatalog.Snapshot snapshot) {
        ensureOpen();
        Objects.requireNonNull(snapshot, "snapshot");

        RenderResourceDelta delta = RenderResourceDelta.between(snapshot(), snapshot);
        if (delta.isEmpty()) {
            revision = snapshot.revision();
            return new ReconcileResult(revision, 0, 0, 0);
        }

        // Reserve generations before allocating native resources. If the counter
        // overflows, fail before staging anything that would need retirement.
        Map<RenderResourceId, Long> stagedGenerations = new LinkedHashMap<>();
        for (RenderResourceDescriptor descriptor : delta.added()) {
            stagedGenerations.put(descriptor.id(), allocateGeneration());
        }
        for (RenderResourceDelta.Updated update : delta.updated()) {
            stagedGenerations.put(update.current().id(), allocateGeneration());
        }

        Map<RenderResourceId, R> staged = new LinkedHashMap<>();
        try {
            for (RenderResourceDescriptor descriptor : delta.added()) {
                staged.put(descriptor.id(), realize(descriptor));
            }
            for (RenderResourceDelta.Updated update : delta.updated()) {
                staged.put(update.current().id(), realize(update.current()));
            }
        } catch (Exception failure) {
            retireStaged(staged.values(), failure);
            throw new ResourceRealizationException("Could not realize render resource snapshot", failure);
        }

        Map<RenderResourceId, Entry<R>> next = new LinkedHashMap<>();
        List<R> retired = new ArrayList<>();
        for (RenderResourceDescriptor descriptor : snapshot.descriptors()) {
            RenderResourceId id = descriptor.id();
            R replacement = staged.get(id);
            if (replacement != null) {
                Entry<R> old = resources.get(id);
                if (old != null) retired.add(old.resource());
                next.put(id, new Entry<>(descriptor, replacement, stagedGenerations.get(id)));
            } else {
                Entry<R> existing = resources.get(id);
                if (existing == null) {
                    IllegalStateException missing = new IllegalStateException(
                        "No realized resource or staged replacement for " + id);
                    retireStaged(staged.values(), missing);
                    throw new ResourceRealizationException("Inconsistent resource delta", missing);
                }
                next.put(id, existing);
            }
        }
        for (Map.Entry<RenderResourceId, Entry<R>> entry : resources.entrySet()) {
            if (!next.containsKey(entry.getKey())) retired.add(entry.getValue().resource());
        }

        resources.clear();
        resources.putAll(next);
        revision = snapshot.revision();

        retireAll(retired);
        return new ReconcileResult(revision, delta.added().size(),
            delta.updated().size(), delta.removed().size());
    }

    /** Drops realized handles without closing them after their owning device has been destroyed. */
    public synchronized List<R> abandonAll() {
        ensureOpen();
        List<R> abandoned = resources.values().stream().map(Entry::resource).toList();
        resources.clear();
        revision = 0;
        return abandoned;
    }

    public synchronized Optional<R> find(RenderResourceId id) {
        ensureOpen();
        Entry<R> entry = resources.get(Objects.requireNonNull(id, "id"));
        return entry == null ? Optional.empty() : Optional.of(entry.resource());
    }

    /** Returns the current realization together with its store-local generation. */
    public synchronized Optional<RealizedResource<R>> findVersioned(RenderResourceId id) {
        ensureOpen();
        Entry<R> entry = resources.get(Objects.requireNonNull(id, "id"));
        return entry == null ? Optional.empty() : Optional.of(
            new RealizedResource<>(id, entry.generation(), entry.resource())
        );
    }

    private long allocateGeneration() {
        long generation = nextGeneration;
        nextGeneration = Math.incrementExact(nextGeneration);
        return generation;
    }

    public synchronized int size() {
        ensureOpen();
        return resources.size();
    }

    public synchronized long revision() {
        ensureOpen();
        return revision;
    }

    private RenderResourceCatalog.Snapshot snapshot() {
        List<RenderResourceDescriptor> descriptors = resources.values().stream()
            .map(Entry::descriptor)
            .toList();
        return new RenderResourceCatalog.Snapshot(Math.max(0, revision), descriptors);
    }

    private R realize(RenderResourceDescriptor descriptor) throws Exception {
        return Objects.requireNonNull(realizer.realize(descriptor),
            "Resource realizer returned null for " + descriptor.id());
    }

    private static <R extends AutoCloseable> void retireStaged(
            Iterable<R> staged, Throwable originalFailure) {
        for (R resource : staged) {
            try {
                resource.close();
            } catch (Exception closeFailure) {
                originalFailure.addSuppressed(closeFailure);
            }
        }
    }

    private static <R extends AutoCloseable> void retireAll(Iterable<R> retired) {
        Exception first = null;
        for (R resource : retired) {
            try {
                resource.close();
            } catch (Exception failure) {
                if (first == null) first = failure;
                else first.addSuppressed(failure);
            }
        }
        if (first != null) {
            throw new ResourceRetirementException(
                "The resource snapshot was committed, but one or more old resources could not be retired",
                first
            );
        }
    }

    private void ensureOpen() {
        if (closed) throw new IllegalStateException("Render resource store is closed");
    }

    @Override
    public synchronized void close() {
        if (closed) return;
        closed = true;
        List<R> retired = resources.values().stream().map(Entry::resource).toList();
        resources.clear();
        retireAll(retired);
    }

    private record Entry<R>(RenderResourceDescriptor descriptor, R resource, long generation) {
    }

    /** A borrowed realization identity; the resource is valid only while its store entry remains current. */
    public record RealizedResource<R>(RenderResourceId id, long generation, R resource) {
        public RealizedResource {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(resource, "resource");
            if (generation <= 0) throw new IllegalArgumentException("generation must be positive");
        }
    }

    @FunctionalInterface
    public interface ResourceRealizer<R> {
        R realize(RenderResourceDescriptor descriptor) throws Exception;
    }

    public record ReconcileResult(long revision, int added, int updated, int removed) {
        public ReconcileResult {
            if (revision < 0 || added < 0 || updated < 0 || removed < 0) {
                throw new IllegalArgumentException("Reconcile counts and revision must not be negative");
            }
        }

        public boolean changed() {
            return added != 0 || updated != 0 || removed != 0;
        }
    }

    public static final class ResourceRealizationException extends RuntimeException {
        public ResourceRealizationException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public static final class ResourceRetirementException extends RuntimeException {
        public ResourceRetirementException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
