package dev.chunkover.lanthanum.core.ui.event;

/** Immutable pointer payload in root-element logical coordinates. */
public record PointerEventData(
    int pointerId,
    double x,
    double y,
    PointerButton button,
    double scrollX,
    double scrollY
) {
    public PointerEventData {
        if (pointerId < 0) throw new IllegalArgumentException("Pointer ID must be non-negative");
        if (!Double.isFinite(x) || !Double.isFinite(y)
            || !Double.isFinite(scrollX) || !Double.isFinite(scrollY)) {
            throw new IllegalArgumentException("Pointer coordinates and scroll deltas must be finite");
        }
        if (button == null) throw new IllegalArgumentException("Pointer button must not be null");
    }

    public static PointerEventData position(int pointerId, double x, double y) {
        return new PointerEventData(pointerId, x, y, PointerButton.NONE, 0, 0);
    }

    public static PointerEventData button(
        int pointerId, double x, double y, PointerButton button
    ) {
        return new PointerEventData(pointerId, x, y, button, 0, 0);
    }

    public static PointerEventData scroll(
        int pointerId, double x, double y, double scrollX, double scrollY
    ) {
        return new PointerEventData(
            pointerId, x, y, PointerButton.NONE, scrollX, scrollY
        );
    }
}
