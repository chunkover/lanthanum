package dev.chunkover.lanthanum.core.render;

import dev.chunkover.lanthanum.core.ui.render.UiRenderList;

/**
 * Immutable retained-UI payload associated with one spatial surface.
 *
 * <p>Logical UI coordinates span [0, width] × [0, height] and map to the
 * surface's normalized UV domain. The payload contains no live UI elements.</p>
 */
public record SpatialUiSnapshot(double width, double height, UiRenderList renderList) {
    public SpatialUiSnapshot {
        if (!Double.isFinite(width) || !Double.isFinite(height) || width <= 0.0 || height <= 0.0) {
            throw new IllegalArgumentException("UI dimensions must be finite and positive");
        }
        if (renderList == null) throw new IllegalArgumentException("renderList must not be null");
    }
}
