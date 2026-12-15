package dev.chunkover.lanthanum.core.ui.render;

import dev.chunkover.lanthanum.core.geometry.Bounds2;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Tessellates logical 2D paths into backend-neutral triangle meshes.
 * The generated command is immutable and can be safely included in an extracted UI frame.
 */
public final class UiPathBuilder {
    private static final double MITER_LIMIT = 4.0;

    private UiPathBuilder() {
    }

    /**
     * Creates a constant-width stroked polyline with miter joins.
     * Miter lengths are limited to four half-widths to avoid unbounded spikes.
     * End caps are butt caps; callers can add discs or other geometry for rounded caps.
     */
    public static CustomGeometryCommand strokePolyline(long elementId, List<UiPoint> points,
                                                        double thickness, ColorRgba color) {
        Objects.requireNonNull(points, "points");
        Objects.requireNonNull(color, "color");
        if (!Double.isFinite(thickness) || thickness <= 0.0) {
            throw new IllegalArgumentException("Thickness must be finite and positive");
        }
        List<UiPoint> path = List.copyOf(points);
        if (path.size() < 2) throw new IllegalArgumentException("A path needs at least two points");

        double half = thickness * 0.5;
        List<UiMeshVertex> vertices = new ArrayList<>(path.size() * 2);
        double minX = Double.POSITIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;

        for (int i = 0; i < path.size(); i++) {
            UiPoint current = path.get(i);
            double nx;
            double ny;
            if (i == 0) {
                double[] normal = normal(path.get(0), path.get(1));
                nx = normal[0]; ny = normal[1];
            } else if (i == path.size() - 1) {
                double[] normal = normal(path.get(i - 1), current);
                nx = normal[0]; ny = normal[1];
            } else {
                double[] before = normal(path.get(i - 1), current);
                double[] after = normal(current, path.get(i + 1));
                double mx = before[0] + after[0];
                double my = before[1] + after[1];
                double length = Math.hypot(mx, my);
                if (length < 1.0e-9) {
                    nx = after[0]; ny = after[1];
                } else {
                    mx /= length; my /= length;
                    double denominator = mx * after[0] + my * after[1];
                    double miter = Math.abs(denominator) < 1.0e-6
                        ? half * MITER_LIMIT : Math.min(half / Math.abs(denominator), half * MITER_LIMIT);
                    nx = mx * (miter / half);
                    ny = my * (miter / half);
                }
            }

            double ox = nx * half;
            double oy = ny * half;
            double lx = current.x() + ox;
            double ly = current.y() + oy;
            double rx = current.x() - ox;
            double ry = current.y() - oy;
            vertices.add(new UiMeshVertex(lx, ly));
            vertices.add(new UiMeshVertex(rx, ry));
            minX = Math.min(minX, Math.min(lx, rx));
            minY = Math.min(minY, Math.min(ly, ry));
            maxX = Math.max(maxX, Math.max(lx, rx));
            maxY = Math.max(maxY, Math.max(ly, ry));
        }

        List<Integer> indices = new ArrayList<>((path.size() - 1) * 6);
        for (int i = 0; i < path.size() - 1; i++) {
            int left = i * 2;
            int right = left + 1;
            int nextLeft = left + 2;
            int nextRight = left + 3;
            indices.add(left); indices.add(right); indices.add(nextLeft);
            indices.add(right); indices.add(nextRight); indices.add(nextLeft);
        }
        return new CustomGeometryCommand(elementId,
            new Bounds2(minX, minY, maxX, maxY), vertices, indices, color);
    }

    /** Tessellates and strokes a quadratic Bézier curve. */
    public static CustomGeometryCommand strokeQuadraticBezier(long elementId, UiPoint start,
            UiPoint control, UiPoint end, int segments, double thickness, ColorRgba color) {
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(control, "control");
        Objects.requireNonNull(end, "end");
        validateSegments(segments);
        List<UiPoint> points = new ArrayList<>(segments + 1);
        for (int i = 0; i <= segments; i++) {
            double t = (double) i / segments;
            double s = 1.0 - t;
            points.add(new UiPoint(
                s * s * start.x() + 2.0 * s * t * control.x() + t * t * end.x(),
                s * s * start.y() + 2.0 * s * t * control.y() + t * t * end.y()
            ));
        }
        return strokePolyline(elementId, points, thickness, color);
    }

    /** Tessellates and strokes a cubic Bézier curve. */
    public static CustomGeometryCommand strokeCubicBezier(long elementId, UiPoint start,
            UiPoint control1, UiPoint control2, UiPoint end, int segments,
            double thickness, ColorRgba color) {
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(control1, "control1");
        Objects.requireNonNull(control2, "control2");
        Objects.requireNonNull(end, "end");
        validateSegments(segments);
        List<UiPoint> points = new ArrayList<>(segments + 1);
        for (int i = 0; i <= segments; i++) {
            double t = (double) i / segments;
            double s = 1.0 - t;
            points.add(new UiPoint(
                s * s * s * start.x() + 3.0 * s * s * t * control1.x()
                    + 3.0 * s * t * t * control2.x() + t * t * t * end.x(),
                s * s * s * start.y() + 3.0 * s * s * t * control1.y()
                    + 3.0 * s * t * t * control2.y() + t * t * t * end.y()
            ));
        }
        return strokePolyline(elementId, points, thickness, color);
    }

    private static void validateSegments(int segments) {
        if (segments < 1 || segments > 1024) {
            throw new IllegalArgumentException("Curve segments must be within [1, 1024]");
        }
    }

    private static double[] normal(UiPoint from, UiPoint to) {
        double dx = to.x() - from.x();
        double dy = to.y() - from.y();
        double length = Math.hypot(dx, dy);
        if (length < 1.0e-9) throw new IllegalArgumentException("Consecutive path points must differ");
        return new double[]{-dy / length, dx / length};
    }
}
