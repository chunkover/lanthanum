package dev.chunkover.lanthanum.api.client.render;

import dev.chunkover.lanthanum.core.render.resource.RenderResourceId;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Stable logical reference to a resource managed by a GPU resource store.
 * Resolves the current realization on every call, so the reference itself can
 * be retained across catalog reconciliation and explicit device recreation.
 * The returned wrapper is borrowed and must not be retained across a later
 * reconciliation, closed, or used after device replacement.
 */
public final class GpuResourceReference<R> {
    private final RenderResourceId id;
    private final Supplier<Optional<Resolution<R>>> resolver;

    GpuResourceReference(RenderResourceId id, Supplier<Optional<Resolution<R>>> resolver) {
        this.id = Objects.requireNonNull(id, "id");
        this.resolver = Objects.requireNonNull(resolver, "resolver");
    }

    public RenderResourceId id() { return id; }

    /** Resolves the current realization, or empty if the ID is not realized. */
    public Optional<R> resolve() {
        return resolveVersioned().map(Resolution::resource);
    }

    /** Resolves the current realization together with its store-local generation. */
    public Optional<Resolution<R>> resolveVersioned() {
        return Objects.requireNonNull(resolver.get(), "Resource resolver returned null");
    }

    /** Resolves the current realization or throws if the ID is not realized. */
    public Resolution<R> requireVersioned() {
        return resolveVersioned().orElseThrow(() ->
            new IllegalStateException("GPU resource is not currently realized: " + id)
        );
    }

    public R require() {
        return resolve().orElseThrow(() ->
            new IllegalStateException("GPU resource is not currently realized: " + id)
        );
    }


    /**
     * Resolves the resource only if the supplied resolution still identifies
     * the current realization. A different generation or wrapper instance is
     * treated as stale. The returned value remains borrowed and is not pinned.
     */
    public Optional<Resolution<R>> resolveIfCurrent(Resolution<R> expected) {
        Objects.requireNonNull(expected, "expected");
        if (!id.equals(expected.id())) return Optional.empty();
        return resolveVersioned().filter(current ->
            current.generation() == expected.generation()
                && current.resource() == expected.resource()
        );
    }

    /**
     * Checks whether a previously captured resolution still identifies the
     * current store realization. This is a point-in-time check, not a lock or
     * an extension of the borrowed resource's lifetime.
     */
    public boolean isCurrent(Resolution<R> expected) {
        return resolveIfCurrent(expected).isPresent();
    }

    /** A borrowed resource together with the identity of this store realization. */
    public record Resolution<R>(RenderResourceId id, long generation, R resource) {
        public Resolution {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(resource, "resource");
            if (generation <= 0) throw new IllegalArgumentException("generation must be positive");
        }
    }
}

