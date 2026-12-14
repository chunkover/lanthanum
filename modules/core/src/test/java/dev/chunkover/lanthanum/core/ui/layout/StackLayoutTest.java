package dev.chunkover.lanthanum.core.ui.layout;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.ui.UiElement;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StackLayoutTest {
    @Test
    void arrangesHorizontalChildrenWithPaddingAndSpacing() {
        UiElement panel = new UiElement().setBounds(new Bounds2(0, 0, 200, 100));
        UiElement first = new UiElement().setPreferredSize(new Size2(40, 20));
        UiElement second = new UiElement().setPreferredSize(new Size2(50, 30));
        panel.addChild(first).addChild(second);

        panel.setLayout(new StackLayout(
            StackDirection.HORIZONTAL, 10,
            new Insets(5, 10, 5, 10),
            CrossAxisAlignment.CENTER
        ));
        panel.layoutTree();

        assertEquals(new Bounds2(10, 40, 50, 60), first.bounds());
        assertEquals(new Bounds2(60, 35, 110, 65), second.bounds());
        panel.close();
    }

    @Test
    void stretchesVerticalChildrenAcrossContentWidth() {
        UiElement panel = new UiElement().setBounds(new Bounds2(0, 0, 100, 120));
        UiElement first = new UiElement().setPreferredSize(new Size2(20, 25));
        UiElement second = new UiElement().setPreferredSize(new Size2(20, 15));
        panel.addChild(first).addChild(second);

        panel.setLayout(new StackLayout(
            StackDirection.VERTICAL, 5,
            new Insets(10, 8, 10, 8),
            CrossAxisAlignment.STRETCH
        ));
        panel.layoutTree();

        assertEquals(new Bounds2(8, 10, 92, 35), first.bounds());
        assertEquals(new Bounds2(8, 40, 92, 55), second.bounds());
        panel.close();
    }

    @Test
    void laysOutNestedContainersFromParentToChild() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 200, 100));
        UiElement column = new UiElement().setPreferredSize(new Size2(80, 80));
        UiElement leaf = new UiElement().setPreferredSize(new Size2(30, 20));
        root.addChild(column);
        column.addChild(leaf);

        root.setLayout(new StackLayout(
            StackDirection.HORIZONTAL, 0, Insets.ZERO, CrossAxisAlignment.START
        ));
        column.setLayout(new StackLayout(
            StackDirection.VERTICAL, 0, Insets.ZERO, CrossAxisAlignment.START
        ));
        root.layoutTree();

        assertEquals(new Bounds2(0, 0, 80, 80), column.bounds());
        assertEquals(new Bounds2(0, 0, 30, 20), leaf.bounds());
        root.close();
    }

    @Test
    void rejectsPaddingThatConsumesContainer() {
        UiElement panel = new UiElement().setBounds(new Bounds2(0, 0, 10, 10));
        UiElement child = new UiElement();
        panel.addChild(child);
        StackLayout layout = new StackLayout(
            StackDirection.VERTICAL, 0,
            new Insets(6, 0, 6, 0),
            CrossAxisAlignment.START
        );
        assertThrows(IllegalStateException.class, () -> layout.arrange(panel));
        panel.close();
    }
}
