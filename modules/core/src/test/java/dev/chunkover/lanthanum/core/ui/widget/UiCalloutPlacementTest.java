package dev.chunkover.lanthanum.core.ui.widget;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.ui.layout.Size2;
import dev.chunkover.lanthanum.core.ui.render.UiPoint;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class UiCalloutPlacementTest {
    private static final Bounds2 VIEWPORT = new Bounds2(0, 0, 400, 240);
    private static final Size2 CARD = new Size2(100, 60);

    @Test
    void prefersRequestedSideWhenNoObstaclesExist() {
        var placement = UiCalloutPlacement.place(
            new UiPoint(200, 120), CARD, VIEWPORT, List.of(),
            UiCalloutPlacement.Side.ABOVE, 12, 8);

        assertEquals(UiCalloutPlacement.Side.ABOVE, placement.side());
        assertEquals(new Bounds2(150, 48, 250, 108), placement.bounds());
        assertEquals(0.0, placement.overlapArea());
    }

    @Test
    void selectsAnotherSideWhenPreferredSideIsBlocked() {
        Bounds2 above = new Bounds2(150, 48, 250, 108);
        var placement = UiCalloutPlacement.place(
            new UiPoint(200, 120), CARD, VIEWPORT, List.of(above),
            UiCalloutPlacement.Side.ABOVE, 12, 8);

        assertNotEquals(UiCalloutPlacement.Side.ABOVE, placement.side());
        assertEquals(0.0, placement.overlapArea());
    }

    @Test
    void clampsCardToViewportEdges() {
        var placement = UiCalloutPlacement.place(
            new UiPoint(8, 8), CARD, VIEWPORT, List.of(),
            UiCalloutPlacement.Side.LEFT, 12, 8);

        assertTrue(placement.bounds().minX() >= 8);
        assertTrue(placement.bounds().minY() >= 8);
        assertTrue(placement.bounds().maxX() <= 392);
        assertTrue(placement.bounds().maxY() <= 232);
    }

    @Test
    void rejectsCardsThatCannotFit() {
        assertThrows(IllegalArgumentException.class, () ->
            UiCalloutPlacement.place(new UiPoint(0, 0), new Size2(500, 60),
                VIEWPORT, List.of(), UiCalloutPlacement.Side.RIGHT, 8, 8));
    }

    @Test
    void returnsBestAvailablePositionWhenAllCandidatesAreBlocked() {
        var placement = UiCalloutPlacement.place(
            new UiPoint(200, 120), CARD, VIEWPORT,
            List.of(new Bounds2(0, 0, 400, 240)),
            UiCalloutPlacement.Side.RIGHT, 12, 8);

        assertTrue(placement.overlapArea() > 0.0);
        assertTrue(placement.bounds().minX() >= 8);
        assertTrue(placement.bounds().maxX() <= 392);
    }
}
