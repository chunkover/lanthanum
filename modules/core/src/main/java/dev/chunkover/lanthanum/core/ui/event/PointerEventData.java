package dev.chunkover.lanthanum.core.ui.event;

/** Immutable pointer payload in root-element logical coordinates. */
public record PointerEventData(
    int pointerId,
    double x,
    double y,
    PointerButton button,
    double scrollX,
    double scrollY,
    PointerSource source
) {
    /** Backwards-compatible constructor for mouse-derived pointer samples. */
    public PointerEventData(
        int pointerId,
        double x,
        double y,
        PointerButton button,
        double scrollX,
        double scrollY
    ) {
        this(pointerId, x, y, button, scrollX, scrollY, PointerSource.MOUSE);
    }

    public PointerEventData {
        if (pointerId < 0) throw new IllegalArgumentException("Pointer ID must be non-negative");
        if (!Double.isFinite(x) || !Double.isFinite(y)
            || !Double.isFinite(scrollX) || !Double.isFinite(scrollY)) {
            throw new IllegalArgumentException("Pointer coordinates and scroll deltas must be finite");
        }
        if (button == null) throw new IllegalArgumentException("Pointer button must not be null");
        if (source == null) throw new IllegalArgumentException("Pointer source must not be null");
    }

    public static PointerEventData position(int pointerId, double x, double y) {
        return position(pointerId, PointerSource.MOUSE, x, y);
    }

    public static PointerEventData position(
        int pointerId, PointerSource source, double x, double y
    ) {
        return new PointerEventData(pointerId, x, y, PointerButton.NONE, 0, 0, source);
    }

    public static PointerEventData button(
        int pointerId, double x, double y, PointerButton button
    ) {
        return button(pointerId, PointerSource.MOUSE, x, y, button);
    }

    public static PointerEventData button(
        int pointerId, PointerSource source, double x, double y, PointerButton button
    ) {
        return new PointerEventData(pointerId, x, y, button, 0, 0, source);
    }

    public static PointerEventData scroll(
        int pointerId, double x, double y, double scrollX, double scrollY
    ) {
        return scroll(pointerId, PointerSource.MOUSE, x, y, scrollX, scrollY);
    }

    public static PointerEventData scroll(
        int pointerId,
        PointerSource source,
        double x,
        double y,
        double scrollX,
        double scrollY
    ) {
        return new PointerEventData(
            pointerId, x, y, PointerButton.NONE, scrollX, scrollY, source
        );
    }
}
