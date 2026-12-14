package dev.chunkover.lanthanum.core.placement;

import dev.chunkover.lanthanum.core.math.Transform3;

import java.util.Optional;

/** Resolves a scene root's world transform from a platform pose snapshot. */
@FunctionalInterface
public interface PlacementStrategy {
    /** Empty means the required anchor is currently unavailable. */
    Optional<Transform3> resolve(PlacementContext context);
}
