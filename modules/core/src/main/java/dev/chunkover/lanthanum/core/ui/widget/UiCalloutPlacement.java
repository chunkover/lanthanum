package dev.chunkover.lanthanum.core.ui.widget;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.ui.layout.Size2;
import dev.chunkover.lanthanum.core.ui.render.UiPoint;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Deterministic, renderer-independent placement solver for anchored callout cards.
 *
 * <p>Candidate cards are placed around the anchor, clamped to the viewport,
 * then scored against occupied rectangles. The solver prefers the requested
 * side when scores are otherwise comparable.</p>
 */
public final class UiCalloutPlacement {
    private static final double EPSILON = 1.0e-9;

    private UiCalloutPlacement() {}

    public enum Side {
        ABOVE, RIGHT, BELOW, LEFT
    }

    public record Placement(Bounds2 bounds, Side side, double overlapArea, double anchorDistance) {
        public Placement {
            Objects.requireNonNull(bounds, "bounds");
            Objects.requireNonNull(side, "side");
            if (!Double.isFinite(overlapArea) || overlapArea < 0.0
                || !Double.isFinite(anchorDistance) || anchorDistance < 0.0) {
                throw new IllegalArgumentException("Placement metrics must be finite and non-negative");
            }
        }
    }

    public record Request(
        UiPoint anchor,
        Size2 cardSize,
        Side preferredSide,
        double gap,
        double margin
    ) {
        public Request {
            Objects.requireNonNull(anchor, "anchor");
            Objects.requireNonNull(cardSize, "cardSize");
            Objects.requireNonNull(preferredSide, "preferredSide");
            if (!Double.isFinite(anchor.x()) || !Double.isFinite(anchor.y())) {
                throw new IllegalArgumentException("Anchor must be finite");
            }
            if (!Double.isFinite(gap) || gap < 0.0
                || !Double.isFinite(margin) || margin < 0.0) {
                throw new IllegalArgumentException("Gap and margin must be finite and non-negative");
            }
        }
    }

    /**
     * Places callouts in input order. Every chosen card becomes an obstacle
     * for later cards, while caller-supplied obstacles apply to the whole group.
     */
    public static List<Placement> placeAll(
        List<Request> requests,
        Bounds2 viewport,
        List<Bounds2> occupied
    ) {
        Objects.requireNonNull(requests, "requests");
        Objects.requireNonNull(viewport, "viewport");
        Objects.requireNonNull(occupied, "occupied");
        List<Request> input = List.copyOf(requests);
        List<Bounds2> obstacles = new ArrayList<>(List.copyOf(occupied));
        List<Placement> placements = new ArrayList<>(input.size());
        for (Request request : input) {
            Placement placement = place(request.anchor(), request.cardSize(), viewport,
                obstacles, request.preferredSide(), request.gap(), request.margin());
            placements.add(placement);
            obstacles.add(placement.bounds());
        }
        return List.copyOf(placements);
    }

    /**
     * Finds the least-obstructed card position. The viewport is a hard boundary;
     * occupied rectangles are soft obstacles and may still overlap if no free
     * placement exists.
     */
    public static Placement place(
        UiPoint anchor,
        Size2 cardSize,
        Bounds2 viewport,
        List<Bounds2> occupied,
        Side preferredSide,
        double gap,
        double margin
    ) {
        Objects.requireNonNull(anchor, "anchor");
        Objects.requireNonNull(cardSize, "cardSize");
        Objects.requireNonNull(viewport, "viewport");
        Objects.requireNonNull(occupied, "occupied");
        Objects.requireNonNull(preferredSide, "preferredSide");
        if (!Double.isFinite(anchor.x()) || !Double.isFinite(anchor.y())) {
            throw new IllegalArgumentException("Anchor must be finite");
        }
        if (!Double.isFinite(gap) || gap < 0.0 || !Double.isFinite(margin) || margin < 0.0) {
            throw new IllegalArgumentException("Gap and margin must be finite and non-negative");
        }
        if (cardSize.width() > viewport.width() - margin * 2.0 + EPSILON
            || cardSize.height() > viewport.height() - margin * 2.0 + EPSILON) {
            throw new IllegalArgumentException("Card does not fit inside viewport with the requested margin");
        }
        List<Bounds2> obstacles = List.copyOf(occupied);
        if (obstacles.stream().anyMatch(Objects::isNull)) {
            throw new NullPointerException("occupied contains null");
        }

        List<Placement> candidates = new ArrayList<>(4);
        for (Side side : Side.values()) {
            Bounds2 proposed = candidate(anchor, cardSize, side, gap);
            Bounds2 clamped = clamp(proposed, viewport, margin);
            double overlap = obstacles.stream().mapToDouble(obstacle -> intersectionArea(clamped, obstacle)).sum();
            double distance = distanceToAnchor(clamped, anchor);
            candidates.add(new Placement(clamped, side, overlap, distance));
        }

        return candidates.stream()
            .min(Comparator
                .comparingDouble((Placement p) -> p.overlapArea() * 1_000_000.0
                    + p.anchorDistance() + (p.side() == preferredSide ? 0.0 : 0.01))
                .thenComparingInt(p -> p.side().ordinal()))
            .orElseThrow();
    }

    private static Bounds2 candidate(UiPoint anchor, Size2 size, Side side, double gap) {
        double x = switch (side) {
            case LEFT -> anchor.x() - gap - size.width();
            case RIGHT -> anchor.x() + gap;
            case ABOVE, BELOW -> anchor.x() - size.width() / 2.0;
        };
        double y = switch (side) {
            case ABOVE -> anchor.y() - gap - size.height();
            case BELOW -> anchor.y() + gap;
            case LEFT, RIGHT -> anchor.y() - size.height() / 2.0;
        };
        return new Bounds2(x, y, x + size.width(), y + size.height());
    }

    private static Bounds2 clamp(Bounds2 value, Bounds2 viewport, double margin) {
        double minX = viewport.minX() + margin;
        double minY = viewport.minY() + margin;
        double maxX = viewport.maxX() - margin - value.width();
        double maxY = viewport.maxY() - margin - value.height();
        double x = Math.max(minX, Math.min(maxX, value.minX()));
        double y = Math.max(minY, Math.min(maxY, value.minY()));
        return new Bounds2(x, y, x + value.width(), y + value.height());
    }

    private static double intersectionArea(Bounds2 a, Bounds2 b) {
        double width = Math.max(0.0, Math.min(a.maxX(), b.maxX()) - Math.max(a.minX(), b.minX()));
        double height = Math.max(0.0, Math.min(a.maxY(), b.maxY()) - Math.max(a.minY(), b.minY()));
        return width * height;
    }

    private static double distanceToAnchor(Bounds2 bounds, UiPoint anchor) {
        double x = Math.max(bounds.minX(), Math.min(bounds.maxX(), anchor.x()));
        double y = Math.max(bounds.minY(), Math.min(bounds.maxY(), anchor.y()));
        return Math.hypot(anchor.x() - x, anchor.y() - y);
    }
}
