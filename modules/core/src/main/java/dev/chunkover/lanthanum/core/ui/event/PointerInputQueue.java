package dev.chunkover.lanthanum.core.ui.event;

import dev.chunkover.lanthanum.core.math.Ray3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Thread-safe, FIFO hand-off for discrete pointer transitions.
 *
 * <p>Platform callbacks enqueue transitions immediately; the client/runtime
 * thread drains them in arrival order. Unlike polling a held-button snapshot,
 * this preserves a press and release that both occur between two ticks.</p>
 *
 * <p>Adjacent movement samples for the same pointer/source may be coalesced
 * through {@link #enqueueMove}. Button transitions and cancellation are never
 * coalesced, and a movement sample never crosses a transition in FIFO order.</p>
 */
public final class PointerInputQueue {
    private final ArrayDeque<PointerInputEvent> events = new ArrayDeque<>();
    private long nextSequence;

    /** Enqueues a pointer event and returns its monotonically increasing sequence. */
    public synchronized long enqueue(
        PointerInputEvent.Type type,
        int pointerId,
        PointerSource source,
        Optional<Ray3> ray,
        PointerButton button
    ) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(ray, "ray");
        Objects.requireNonNull(button, "button");
        if (pointerId < 0) throw new IllegalArgumentException("Pointer ID must be non-negative");
        if ((type == PointerInputEvent.Type.PRESS || type == PointerInputEvent.Type.RELEASE)
            && button == PointerButton.NONE) {
            throw new IllegalArgumentException("Button transitions require a concrete button");
        }
        if (type != PointerInputEvent.Type.PRESS && type != PointerInputEvent.Type.RELEASE
            && button != PointerButton.NONE) {
            throw new IllegalArgumentException("Only button transitions may carry a button");
        }
        if ((type == PointerInputEvent.Type.PRESS || type == PointerInputEvent.Type.RELEASE)
            && ray.isEmpty()) {
            throw new IllegalArgumentException("Button transitions require a world-space ray");
        }
        long sequence = nextSequence++;
        events.addLast(new PointerInputEvent(sequence, type, pointerId, source, ray, button));
        return sequence;
    }

    /**
     * Enqueues a movement sample, replacing only an adjacent trailing MOVE for
     * the same pointer/source. This bounds stale movement backlog without
     * changing the relative order of any discrete transition.
     */
    public synchronized long enqueueMove(
        int pointerId, PointerSource source, Optional<Ray3> ray
    ) {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(ray, "ray");
        if (pointerId < 0) throw new IllegalArgumentException("Pointer ID must be non-negative");

        long sequence = nextSequence++;
        PointerInputEvent tail = events.peekLast();
        if (tail != null && tail.type() == PointerInputEvent.Type.MOVE
            && tail.pointerId() == pointerId && tail.source() == source) {
            events.removeLast();
        }
        events.addLast(new PointerInputEvent(
            sequence, PointerInputEvent.Type.MOVE, pointerId, source, ray, PointerButton.NONE
        ));
        return sequence;
    }

    /** Removes and returns all currently queued events in FIFO order. */
    public synchronized List<PointerInputEvent> drain() {
        if (events.isEmpty()) return List.of();
        List<PointerInputEvent> drained = new ArrayList<>(events);
        events.clear();
        return List.copyOf(drained);
    }

    public synchronized int size() {
        return events.size();
    }

    public synchronized boolean isEmpty() {
        return events.isEmpty();
    }

    /** Immutable discrete pointer input event. */
    public record PointerInputEvent(
        long sequence,
        Type type,
        int pointerId,
        PointerSource source,
        Optional<Ray3> ray,
        PointerButton button
    ) {
        public PointerInputEvent {
            if (sequence < 0) throw new IllegalArgumentException("Sequence must be non-negative");
            Objects.requireNonNull(type, "type");
            if (pointerId < 0) throw new IllegalArgumentException("Pointer ID must be non-negative");
            Objects.requireNonNull(source, "source");
            Objects.requireNonNull(ray, "ray");
            Objects.requireNonNull(button, "button");
        }

        public enum Type {
            MOVE,
            PRESS,
            RELEASE,
            CANCEL
        }
    }
}
