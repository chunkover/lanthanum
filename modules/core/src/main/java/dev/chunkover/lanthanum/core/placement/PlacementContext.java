package dev.chunkover.lanthanum.core.placement;

import dev.chunkover.lanthanum.core.math.Transform3;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Platform-supplied pose snapshot for resolving placement strategies.
 * Entity keys are opaque adapter-defined identifiers, never Minecraft classes.
 */
public record PlacementContext(
    Optional<Transform3> cameraTransform,
    Map<String, Transform3> entityTransforms
) {
    public PlacementContext {
        Objects.requireNonNull(cameraTransform, "cameraTransform");
        Objects.requireNonNull(entityTransforms, "entityTransforms");
        entityTransforms = Map.copyOf(entityTransforms);
        for (Map.Entry<String, Transform3> entry : entityTransforms.entrySet()) {
            if (entry.getKey() == null || entry.getKey().isBlank() || entry.getValue() == null) {
                throw new IllegalArgumentException("Entity pose entries require non-blank IDs and transforms");
            }
        }
    }

    public static PlacementContext empty() {
        return new PlacementContext(Optional.empty(), Map.of());
    }

    public static PlacementContext camera(Transform3 cameraTransform) {
        return new PlacementContext(Optional.of(Objects.requireNonNull(cameraTransform)), Map.of());
    }
}
