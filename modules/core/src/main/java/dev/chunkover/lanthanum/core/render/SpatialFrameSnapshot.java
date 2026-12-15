package dev.chunkover.lanthanum.core.render;

import java.util.List;

/** Immutable geometry snapshot extracted from one spatial runtime frame. */
public record SpatialFrameSnapshot(List<SpatialSurfaceSnapshot> surfaces) {
    public SpatialFrameSnapshot {
        surfaces = List.copyOf(surfaces);
    }

    public boolean isEmpty() {
        return surfaces.isEmpty();
    }

    public int surfaceCount() {
        return surfaces.size();
    }
}
