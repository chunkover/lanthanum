package dev.chunkover.lanthanum.core.ui.render;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TextureRegionTest {
    @Test void exposesNormalizedDimensions() {
        TextureRegion region = new TextureRegion(0.25, 0.125, 0.75, 0.625);
        assertEquals(0.5, region.width());
        assertEquals(0.5, region.height());
    }

    @Test void fullRegionCoversTexture() {
        assertEquals(new TextureRegion(0, 0, 1, 1), TextureRegion.FULL);
    }

    @Test void rejectsInvalidOrEmptyRegions() {
        assertThrows(IllegalArgumentException.class, () -> new TextureRegion(-0.1, 0, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new TextureRegion(0, 0, 1.1, 1));
        assertThrows(IllegalArgumentException.class, () -> new TextureRegion(0.5, 0, 0.5, 1));
        assertThrows(IllegalArgumentException.class, () -> new TextureRegion(0, Double.NaN, 1, 1));
    }
}
