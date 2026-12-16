package dev.chunkover.lanthanum.core.render.resource;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Deterministic difference between two resource catalog snapshots.
 *
 * <p>Loader adapters can use this value to reconcile native resources without
 * rebuilding entries whose immutable declarations have not changed. The
 * delta contains declarations only; applying it and managing GPU lifetimes
 * remains the responsibility of the active backend.</p>
 */
public record RenderResourceDelta(
    long fromRevision,
    long toRevision,
    List<RenderResourceDescriptor> added,
    List<Updated> updated,
    List<RenderResourceDescriptor> removed
) {
    public RenderResourceDelta {
        if (fromRevision < 0 || toRevision < 0) {
            throw new IllegalArgumentException("Revisions must not be negative");
        }
        added = List.copyOf(Objects.requireNonNull(added, "added"));
        updated = List.copyOf(Objects.requireNonNull(updated, "updated"));
        removed = List.copyOf(Objects.requireNonNull(removed, "removed"));
    }

    /**
     * Compares snapshots by resource ID and descriptor equality.
     *
     * <p>Added and updated entries follow the new snapshot's registration
     * order. Removed entries follow the previous snapshot's registration
     * order. A descriptor with the same ID but a different descriptor type
     * or value is reported as an update.</p>
     */
    public static RenderResourceDelta between(
        RenderResourceCatalog.Snapshot previous,
        RenderResourceCatalog.Snapshot current
    ) {
        Objects.requireNonNull(previous, "previous");
        Objects.requireNonNull(current, "current");

        Map<RenderResourceId, RenderResourceDescriptor> oldById = index(previous);
        Map<RenderResourceId, RenderResourceDescriptor> newById = index(current);

        List<RenderResourceDescriptor> added = new ArrayList<>();
        List<Updated> updated = new ArrayList<>();
        for (RenderResourceDescriptor next : current.descriptors()) {
            RenderResourceDescriptor old = oldById.get(next.id());
            if (old == null) {
                added.add(next);
            } else if (!old.equals(next)) {
                updated.add(new Updated(old, next));
            }
        }

        List<RenderResourceDescriptor> removed = new ArrayList<>();
        for (RenderResourceDescriptor old : previous.descriptors()) {
            if (!newById.containsKey(old.id())) {
                removed.add(old);
            }
        }

        return new RenderResourceDelta(
            previous.revision(), current.revision(), added, updated, removed
        );
    }

    public boolean isEmpty() {
        return added.isEmpty() && updated.isEmpty() && removed.isEmpty();
    }

    private static Map<RenderResourceId, RenderResourceDescriptor> index(
        RenderResourceCatalog.Snapshot snapshot
    ) {
        Map<RenderResourceId, RenderResourceDescriptor> result = new LinkedHashMap<>();
        for (RenderResourceDescriptor descriptor : snapshot.descriptors()) {
            result.put(descriptor.id(), descriptor);
        }
        return result;
    }

    /** A resource whose declaration changed while retaining its stable ID. */
    public record Updated(
        RenderResourceDescriptor previous,
        RenderResourceDescriptor current
    ) {
        public Updated {
            Objects.requireNonNull(previous, "previous");
            Objects.requireNonNull(current, "current");
            if (!previous.id().equals(current.id())) {
                throw new IllegalArgumentException("Updated resources must retain the same ID");
            }
        }
    }
}
