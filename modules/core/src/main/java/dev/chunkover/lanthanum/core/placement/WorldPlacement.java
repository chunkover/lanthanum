package dev.chunkover.lanthanum.core.placement;

import dev.chunkover.lanthanum.core.math.Transform3;

import java.util.Objects;
import java.util.Optional;

/** Fixed world-space placement independent of camera or entity state. */
public record WorldPlacement(Transform3 transform) implements PlacementStrategy {
    public WorldPlacement {
        Objects.requireNonNull(transform, "transform");
    }

    @Override
    public Optional<Transform3> resolve(PlacementContext context) {
        Objects.requireNonNull(context, "context");
        return Optional.of(transform);
    }
}
