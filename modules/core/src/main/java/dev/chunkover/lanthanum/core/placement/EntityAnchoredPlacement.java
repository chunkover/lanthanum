package dev.chunkover.lanthanum.core.placement;

import dev.chunkover.lanthanum.core.math.Transform3;

import java.util.Objects;
import java.util.Optional;

/** Places a scene relative to an entity pose supplied by the platform adapter. */
public record EntityAnchoredPlacement(
    String entityKey,
    Transform3 offset
) implements PlacementStrategy {
    public EntityAnchoredPlacement {
        Objects.requireNonNull(entityKey, "entityKey");
        Objects.requireNonNull(offset, "offset");
        if (entityKey.isBlank()) throw new IllegalArgumentException("Entity key must not be blank");
    }

    @Override
    public Optional<Transform3> resolve(PlacementContext context) {
        Objects.requireNonNull(context, "context");
        return Optional.ofNullable(context.entityTransforms().get(entityKey))
            .map(entity -> entity.combine(offset));
    }
}
