package dev.chunkover.lanthanum.core.placement;

import dev.chunkover.lanthanum.core.math.Transform3;

import java.util.Objects;
import java.util.Optional;

/**
 * Places a scene at a transform relative to the camera pose.
 * The camera adapter defines the camera basis; the offset is expressed in it.
 */
public record CameraRelativePlacement(Transform3 offset) implements PlacementStrategy {
    public CameraRelativePlacement {
        Objects.requireNonNull(offset, "offset");
    }

    @Override
    public Optional<Transform3> resolve(PlacementContext context) {
        Objects.requireNonNull(context, "context");
        return context.cameraTransform().map(camera -> camera.combine(offset));
    }
}
