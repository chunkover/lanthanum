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
    private final Supplier<Optional<R>> resolver;

    GpuResourceReference(RenderResourceId id, Supplier<Optional<R>> resolver) {
        this.id = Objects.requireNonNull(id, "id");
        this.resolver = Objects.requireNonNull(resolver, "resolver");
    }

    public RenderResourceId id() { return id; }

    /** Resolves the current realization, or empty if the ID is not realized. */
    public Optional<R> resolve() {
        return Objects.requireNonNull(resolver.get(), "Resource resolver returned null");
    }

    /** Resolves the current realization or throws if the ID is not realized. */
    public R require() {
        return resolve().orElseThrow(() ->
            new IllegalStateException("GPU resource is not currently realized: " + id)
        );
    }
}
