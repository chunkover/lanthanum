package dev.chunkover.lanthanum.core.render;

import dev.chunkover.lanthanum.core.math.Transform3;
import dev.chunkover.lanthanum.core.scene.SpatialNode;
import dev.chunkover.lanthanum.core.ui.render.UiRenderExtractor;
import dev.chunkover.lanthanum.core.scene.SurfaceGeometry;
import dev.chunkover.lanthanum.core.runtime.SpatialInstance;
import dev.chunkover.lanthanum.core.runtime.SpatialRuntime;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Converts mutable runtime scenes into immutable, backend-neutral surface data.
 *
 * <p>Only geometry that exposes {@code SurfaceGeometry.pointAt} is renderable
 * by this generic extractor. Hit-test-only geometry remains valid and is
 * intentionally omitted. Custom surfaces are tessellated on the owning thread;
 * platform renderers receive only immutable values and never call mod geometry.</p>
 */
public final class SpatialFrameExtractor {
    private final int segmentsU;
    private final int segmentsV;
    private final UiRenderExtractor uiRenderExtractor = new UiRenderExtractor();

    public SpatialFrameExtractor() {
        this(16, 16);
    }

    public SpatialFrameExtractor(int segmentsU, int segmentsV) {
        if (segmentsU < 1 || segmentsU > 256 || segmentsV < 1 || segmentsV > 256) {
            throw new IllegalArgumentException("Tessellation segments must be within [1, 256]");
        }
        this.segmentsU = segmentsU;
        this.segmentsV = segmentsV;
    }

    public SpatialFrameSnapshot extract(SpatialRuntime runtime) {
        Objects.requireNonNull(runtime, "runtime");
        List<SpatialSurfaceSnapshot> surfaces = new ArrayList<>();
        for (SpatialInstance instance : runtime.instances()) {
            if (!instance.isAvailable()) continue;
            SpatialNode root = instance.scene().root();
            extractNode(root, root.localTransform(), surfaces);
        }
        return new SpatialFrameSnapshot(surfaces);
    }

    private void extractNode(
        SpatialNode node,
        Transform3 worldTransform,
        List<SpatialSurfaceSnapshot> output
    ) {
        if (!node.isVisible()) return;

        Optional<SurfaceGeometry> geometry = node.surfaceGeometry();
        if (geometry.isPresent()) {
            createSurface(node, worldTransform, geometry.get()).ifPresent(output::add);
        }

        for (SpatialNode child : node.children()) {
            extractNode(child, worldTransform.combine(child.localTransform()), output);
        }
    }

    private Optional<SpatialSurfaceSnapshot> createSurface(
        SpatialNode node,
        Transform3 worldTransform,
        SurfaceGeometry geometry
    ) {
        int columns = segmentsU + 1;
        List<SurfaceVertex> vertices = new ArrayList<>(columns * (segmentsV + 1));
        for (int y = 0; y <= segmentsV; y++) {
            double v = (double) y / segmentsV;
            for (int x = 0; x <= segmentsU; x++) {
                double u = (double) x / segmentsU;
                Optional<dev.chunkover.lanthanum.core.math.Vec3> point = geometry.pointAt(u, v);
                if (point.isEmpty()) return Optional.empty();
                vertices.add(new SurfaceVertex(point.get(), u, v));
            }
        }

        List<Integer> indices = new ArrayList<>(segmentsU * segmentsV * 6);
        for (int y = 0; y < segmentsV; y++) {
            for (int x = 0; x < segmentsU; x++) {
                int topLeft = y * columns + x;
                int topRight = topLeft + 1;
                int bottomLeft = topLeft + columns;
                int bottomRight = bottomLeft + 1;
                indices.add(topLeft);
                indices.add(topRight);
                indices.add(bottomRight);
                indices.add(topLeft);
                indices.add(bottomRight);
                indices.add(bottomLeft);
            }
        }

        Optional<SpatialUiSnapshot> ui = node.uiRoot().map(root -> new SpatialUiSnapshot(
            root.bounds().width(),
            root.bounds().height(),
            uiRenderExtractor.extract(root)
        ));

        return Optional.of(new SpatialSurfaceSnapshot(
            node.id(), worldTransform, node.isInteractive(), vertices, indices, ui
        ));
    }
}
