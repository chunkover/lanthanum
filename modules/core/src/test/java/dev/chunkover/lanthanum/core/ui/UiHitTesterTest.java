package dev.chunkover.lanthanum.core.ui;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UiHitTesterTest {
    private final UiHitTester hitTester = new UiHitTester();

    @Test
    void resolvesNestedChildCoordinates() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 200, 100))
            .setHitTestEnabled(false);
        UiElement panel = new UiElement().setBounds(new Bounds2(10, 10, 110, 90));
        UiElement button = new UiElement().setBounds(new Bounds2(5, 5, 45, 25));
        root.addChild(panel);
        panel.addChild(button);

        assertSame(button, hitTester.hitTest(root, 20, 20).orElseThrow());
        assertSame(panel, hitTester.hitTest(root, 80, 70).orElseThrow());
        assertTrue(hitTester.hitTest(root, 150, 50).isEmpty());
        root.close();
    }

    @Test
    void laterSiblingIsTopmost() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        UiElement lower = new UiElement().setBounds(new Bounds2(10, 10, 60, 60));
        UiElement upper = new UiElement().setBounds(new Bounds2(20, 20, 70, 70));
        root.addChild(lower).addChild(upper);

        assertSame(upper, hitTester.hitTest(root, 30, 30).orElseThrow());
        root.close();
    }

    @Test
    void invisibleOrDisabledAncestorBlocksDescendantHits() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100))
            .setHitTestEnabled(false);
        UiElement panel = new UiElement()
            .setBounds(new Bounds2(10, 10, 90, 90))
            .setEnabled(false);
        UiElement button = new UiElement().setBounds(new Bounds2(0, 0, 40, 20));
        root.addChild(panel);
        panel.addChild(button);

        assertTrue(hitTester.hitTest(root, 20, 20).isEmpty());
        root.close();
    }

    @Test
    void allowsOverflowUntilClippingIsAdded() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        UiElement panel = new UiElement().setBounds(new Bounds2(10, 10, 30, 30));
        UiElement popup = new UiElement().setBounds(new Bounds2(25, 0, 55, 20));
        root.addChild(panel);
        panel.addChild(popup);

        assertSame(popup, hitTester.hitTest(root, 40, 15).orElseThrow());
        root.close();
    }

    @Test
    void rejectsNonFiniteCoordinates() {
        UiElement root = new UiElement();
        assertThrows(IllegalArgumentException.class,
            () -> hitTester.hitTest(root, Double.NaN, 0));
        root.close();
    }
}
