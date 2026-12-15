package dev.chunkover.lanthanum.fabric;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.math.Transform3;
import dev.chunkover.lanthanum.core.math.Vec3;
import dev.chunkover.lanthanum.core.render.SpatialFrameSnapshot;
import dev.chunkover.lanthanum.core.render.SpatialSurfaceSnapshot;
import dev.chunkover.lanthanum.core.render.SpatialUiSnapshot;
import dev.chunkover.lanthanum.core.ui.render.ColorRgba;
import dev.chunkover.lanthanum.core.ui.render.CustomGeometryCommand;
import dev.chunkover.lanthanum.core.ui.render.FillRectCommand;
import dev.chunkover.lanthanum.core.ui.render.StrokeRectCommand;
import dev.chunkover.lanthanum.core.ui.render.TextAlignment;
import dev.chunkover.lanthanum.core.ui.render.TextCommand;
import dev.chunkover.lanthanum.core.ui.render.UiRenderCommand;
import dev.chunkover.lanthanum.api.render.UiRenderContext;
import dev.chunkover.lanthanum.api.render.UiRenderers;
import dev.chunkover.lanthanum.core.ui.render.UiMeshVertex;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import org.joml.Quaternionf;

import java.util.Optional;
import java.util.Map;
/**
 * First Fabric consumer of the backend-neutral spatial frame snapshot.
 *
 * <p>This initial adapter intentionally uses Minecraft's debug quad pipeline
 * as a visible prototype. It renders extracted surface triangles and filled
 * UI rectangles. UI primitives are subdivided over the captured UV mesh so
 * they follow curved surfaces; text, image resources, and materials remain future work.</p>
 */
final class FabricSpatialRenderer {
    private static final ColorRgba SURFACE_TINT = new ColorRgba(0.12, 0.72, 0.92, 1.0);
    private static final double UI_DEPTH_BIAS = 0.001;
    private static final int UI_RECTANGLE_SUBDIVISIONS = 8;

    private FabricSpatialRenderer() {
    }

    static void submit(SpatialFrameSnapshot frame, PoseStack poseStack,
                       net.minecraft.client.renderer.SubmitNodeCollector collector) {
        if (frame == null || frame.isEmpty() || poseStack == null) return;

        for (SpatialSurfaceSnapshot surface : frame.surfaces()) {
            Transform3 transform = surface.worldTransform();
            poseStack.pushPose();
            try {
                poseStack.translate(
                    transform.translation().x(),
                    transform.translation().y(),
                    transform.translation().z()
                );
                Quaternionf rotation = new Quaternionf(
                    (float) transform.rotation().x(),
                    (float) transform.rotation().y(),
                    (float) transform.rotation().z(),
                    (float) transform.rotation().w()
                );
                poseStack.last().pose().rotate(rotation);
                poseStack.last().normal().rotate(rotation);
                poseStack.scale(
                    (float) transform.scale().x(),
                    (float) transform.scale().y(),
                    (float) transform.scale().z()
                );
                collector.submitCustomGeometry(
                    poseStack,
                    RenderTypes.debugQuads(),
                    (pose, vertices) -> emitSurface(surface, pose, vertices)
                );
                surface.ui().ifPresent(ui -> {
                    submitTextCommands(surface, ui, poseStack, collector);
                    submitCustomCommands(surface, ui, poseStack, collector);
                });
            } finally {
                poseStack.popPose();
            }
        }
    }

    private static void emitSurface(SpatialSurfaceSnapshot surface,
                                    PoseStack.Pose pose, VertexConsumer output) {
        var mesh = surface.vertices();
        var indices = surface.triangleIndices();

        // debugQuads is a quad pipeline. Repeating the third vertex converts
        // each indexed triangle into a degenerate quad without changing its area.
        for (int i = 0; i < indices.size(); i += 3) {
            Vec3 a = mesh.get(indices.get(i)).position();
            Vec3 b = mesh.get(indices.get(i + 1)).position();
            Vec3 c = mesh.get(indices.get(i + 2)).position();
            emitQuad(output, pose, a, b, c, c, SURFACE_TINT);
        }

        surface.ui().ifPresent(ui -> emitUi(surface, ui, pose, output));
    }



    private static void submitCustomCommands(SpatialSurfaceSnapshot surface, SpatialUiSnapshot ui,
                                             PoseStack poseStack,
                                             net.minecraft.client.renderer.SubmitNodeCollector collector) {
        for (UiRenderCommand command : ui.renderList().commands()) {
            if (command instanceof FillRectCommand
                || command instanceof StrokeRectCommand
                || command instanceof CustomGeometryCommand
                || command instanceof TextCommand) {
                continue;
            }
            UiRenderers.dispatch(command, new UiRenderContext(surface, ui,
                Map.of(PoseStack.class, poseStack,
                    net.minecraft.client.renderer.SubmitNodeCollector.class, collector)));
        }
    }

    private static void submitTextCommands(SpatialSurfaceSnapshot surface, SpatialUiSnapshot ui,
                                           PoseStack poseStack,
                                           net.minecraft.client.renderer.SubmitNodeCollector collector) {
        Font font = Minecraft.getInstance().font;
        for (UiRenderCommand command : ui.renderList().commands()) {
            if (!(command instanceof TextCommand text) || text.text().isEmpty()) continue;
            Bounds2 bounds = text.bounds();
            double u = bounds.minX() / ui.width();
            double v = 1.0 - bounds.minY() / ui.height();
            if (u < 0.0 || u > 1.0 || v < 0.0 || v > 1.0) continue;

            Vec3 origin = surface.pointAt(u, v).orElse(null);
            Vec3 left = surface.pointAt(0.0, v).orElse(null);
            Vec3 right = surface.pointAt(1.0, v).orElse(null);
            Vec3 bottom = surface.pointAt(u, 0.0).orElse(null);
            Vec3 top = surface.pointAt(u, 1.0).orElse(null);
            if (origin == null || left == null || right == null || bottom == null || top == null) continue;

            double unitsPerLogicalX = left.distanceTo(right) / ui.width();
            double unitsPerLogicalY = bottom.distanceTo(top) / ui.height();
            double glyphScale = text.fontSize() / 9.0;
            double scaleX = unitsPerLogicalX * glyphScale;
            double scaleY = unitsPerLogicalY * glyphScale;
            if (!(scaleX > 0.0) || !(scaleY > 0.0)
                || !Double.isFinite(scaleX) || !Double.isFinite(scaleY)) continue;

            float measuredWidth = font.width(text.text());
            float logicalTextWidth = (float) (measuredWidth * glyphScale);
            float logicalX = (float) bounds.minX();
            if (text.alignment() == TextAlignment.CENTER) {
                logicalX += (float) ((bounds.width() - logicalTextWidth) * 0.5);
            } else if (text.alignment() == TextAlignment.END) {
                logicalX += (float) (bounds.width() - logicalTextWidth);
            }

            double alignedU = logicalX / ui.width();
            Vec3 alignedOrigin = surface.pointAt(alignedU, v).orElse(null);
            if (alignedOrigin == null) continue;

            poseStack.pushPose();
            try {
                poseStack.translate(
                    alignedOrigin.x(), alignedOrigin.y(), alignedOrigin.z() + UI_DEPTH_BIAS * 2.0
                );
                poseStack.scale((float) scaleX, (float) -scaleY, 1.0f);
                collector.submitText(
                    poseStack,
                    0.0f,
                    0.0f,
                    Component.literal(text.text()).getVisualOrderText(),
                    false,
                    Font.DisplayMode.NORMAL,
                    0x00F000F0,
                    toArgb(text.color()),
                    0,
                    0
                );
            } finally {
                poseStack.popPose();
            }
        }
    }

    private static int toArgb(ColorRgba color) {
        int alpha = Math.round((float) color.alpha() * 255.0f);
        int red = Math.round((float) color.red() * 255.0f);
        int green = Math.round((float) color.green() * 255.0f);
        int blue = Math.round((float) color.blue() * 255.0f);
        return (alpha << 24) | (red << 16) | (green << 8) | blue;
    }

    private static void emitUi(SpatialSurfaceSnapshot surface, SpatialUiSnapshot ui,
                               PoseStack.Pose pose, VertexConsumer output) {
        for (UiRenderCommand command : ui.renderList().commands()) {
            if (command instanceof FillRectCommand fill) {
                emitUiRectangle(surface, ui, fill.bounds(), pose, output, fill.color());
            } else if (command instanceof StrokeRectCommand stroke) {
                emitUiStroke(surface, ui, stroke, pose, output);
            } else if (command instanceof CustomGeometryCommand geometry) {
                emitCustomGeometry(surface, ui, geometry, pose, output);
            }
        }
    }

    private static void emitCustomGeometry(SpatialSurfaceSnapshot surface, SpatialUiSnapshot ui,
                                           CustomGeometryCommand geometry, PoseStack.Pose pose,
                                           VertexConsumer output) {
        var vertices = geometry.vertices();
        var indices = geometry.triangleIndices();
        for (int i = 0; i < indices.size(); i += 3) {
            UiMeshVertex a = vertices.get(indices.get(i));
            UiMeshVertex b = vertices.get(indices.get(i + 1));
            UiMeshVertex c = vertices.get(indices.get(i + 2));
            Vec3 pa = surface.pointAt(a.x() / ui.width(), 1.0 - a.y() / ui.height())
                .map(FabricSpatialRenderer::offset).orElse(null);
            Vec3 pb = surface.pointAt(b.x() / ui.width(), 1.0 - b.y() / ui.height())
                .map(FabricSpatialRenderer::offset).orElse(null);
            Vec3 pc = surface.pointAt(c.x() / ui.width(), 1.0 - c.y() / ui.height())
                .map(FabricSpatialRenderer::offset).orElse(null);
            if (pa == null || pb == null || pc == null) continue;
            ColorRgba colorA = a.color() == null ? geometry.color() : a.color();
            ColorRgba colorB = b.color() == null ? geometry.color() : b.color();
            ColorRgba colorC = c.color() == null ? geometry.color() : c.color();
            vertex(output, pose, pa, colorA);
            vertex(output, pose, pb, colorB);
            vertex(output, pose, pc, colorC);
            vertex(output, pose, pc, colorC);
        }
    }

    private static void emitUiRectangle(SpatialSurfaceSnapshot surface, SpatialUiSnapshot ui,
                                        Bounds2 bounds, PoseStack.Pose pose,
                                        VertexConsumer output, ColorRgba color) {
        double u0 = bounds.minX() / ui.width();
        double u1 = bounds.maxX() / ui.width();
        double v0 = 1.0 - bounds.maxY() / ui.height();
        double v1 = 1.0 - bounds.minY() / ui.height();

        for (int y = 0; y < UI_RECTANGLE_SUBDIVISIONS; y++) {
            double va = v0 + (v1 - v0) * y / UI_RECTANGLE_SUBDIVISIONS;
            double vb = v0 + (v1 - v0) * (y + 1) / UI_RECTANGLE_SUBDIVISIONS;
            for (int x = 0; x < UI_RECTANGLE_SUBDIVISIONS; x++) {
                double ua = u0 + (u1 - u0) * x / UI_RECTANGLE_SUBDIVISIONS;
                double ub = u0 + (u1 - u0) * (x + 1) / UI_RECTANGLE_SUBDIVISIONS;
                Optional<Vec3> topLeft = surface.pointAt(ua, vb);
                Optional<Vec3> topRight = surface.pointAt(ub, vb);
                Optional<Vec3> bottomRight = surface.pointAt(ub, va);
                Optional<Vec3> bottomLeft = surface.pointAt(ua, va);
                if (topLeft.isEmpty() || topRight.isEmpty()
                    || bottomRight.isEmpty() || bottomLeft.isEmpty()) continue;
                emitQuad(output, pose, offset(topLeft.get()), offset(topRight.get()),
                    offset(bottomRight.get()), offset(bottomLeft.get()), color);
            }
        }
    }

    private static void emitUiStroke(SpatialSurfaceSnapshot surface, SpatialUiSnapshot ui,
                                     StrokeRectCommand stroke, PoseStack.Pose pose,
                                     VertexConsumer output) {
        Bounds2 b = stroke.bounds();
        double t = Math.min(stroke.thickness(), Math.min(b.width(), b.height()) * 0.499);
        ColorRgba color = stroke.color();
        emitUiRectangle(surface, ui, new Bounds2(b.minX(), b.minY(), b.maxX(), b.minY() + t),
            pose, output, color);
        emitUiRectangle(surface, ui, new Bounds2(b.minX(), b.maxY() - t, b.maxX(), b.maxY()),
            pose, output, color);
        emitUiRectangle(surface, ui, new Bounds2(b.minX(), b.minY() + t, b.minX() + t, b.maxY() - t),
            pose, output, color);
        emitUiRectangle(surface, ui, new Bounds2(b.maxX() - t, b.minY() + t, b.maxX(), b.maxY() - t),
            pose, output, color);
    }

    private static Vec3 offset(Vec3 point) {
        return point.add(new Vec3(0.0, 0.0, UI_DEPTH_BIAS));
    }

    private static void emitQuad(VertexConsumer output, PoseStack.Pose pose,
                                 Vec3 a, Vec3 b, Vec3 c, Vec3 d, ColorRgba color) {
        vertex(output, pose, a, color);
        vertex(output, pose, b, color);
        vertex(output, pose, c, color);
        vertex(output, pose, d, color);
    }

    private static void vertex(VertexConsumer output, PoseStack.Pose pose,
                               Vec3 point, ColorRgba color) {
        output.addVertex(pose, (float) point.x(), (float) point.y(), (float) point.z())
            .setColor((float) color.red(), (float) color.green(),
                (float) color.blue(), (float) color.alpha());
    }
}
