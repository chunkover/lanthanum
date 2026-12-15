package dev.chunkover.lanthanum.api.render;

import dev.chunkover.lanthanum.core.render.SpatialSurfaceSnapshot;
import dev.chunkover.lanthanum.core.render.SpatialUiSnapshot;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Read-only frame context shared by custom UI renderers on all supported loaders.
 *
 * <p>The platform object map is an escape hatch for native rendering APIs. Its
 * keys and values are supplied by the active loader adapter; code using only
 * the common snapshots remains loader-independent. Native objects are valid
 * only for the duration of the renderer callback and must not be retained by
 * deferred submissions.</p>
 */
public final class UiRenderContext {
    private final SpatialSurfaceSnapshot surface;
    private final SpatialUiSnapshot ui;
    private final Map<Class<?>, Object> platformObjects;

    public UiRenderContext(SpatialSurfaceSnapshot surface, SpatialUiSnapshot ui,
                           Map<Class<?>, ?> platformObjects) {
        this.surface = Objects.requireNonNull(surface, "surface");
        this.ui = Objects.requireNonNull(ui, "ui");
        Objects.requireNonNull(platformObjects, "platformObjects");
        this.platformObjects = Map.copyOf(platformObjects);
    }

    public SpatialSurfaceSnapshot surface() {
        return surface;
    }

    public SpatialUiSnapshot ui() {
        return ui;
    }

    /** Returns a native render handle when the active loader provides one. */
    public <T> Optional<T> platformObject(Class<T> type) {
        Objects.requireNonNull(type, "type");
        Object value = platformObjects.get(type);
        return value == null ? Optional.empty() : Optional.of(type.cast(value));
    }
}
