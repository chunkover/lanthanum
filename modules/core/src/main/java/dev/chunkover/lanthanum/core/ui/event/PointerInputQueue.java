package dev.chunkover.lanthanum.core.ui.event;

import dev.chunkover.lanthanum.core.math.Ray3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Bounded, thread-safe FIFO hand-off for discrete pointer transitions.
 *
 * <p>Adjacent movement samples for the same pointer/source are coalesced.
 * If the bounded queue fills, the affected pointer's pending events are
 * replaced by an out-of-band CANCEL marker. Further events for that pointer
 * are rejected until the next drain. This deliberately fails closed: an
 * overflow can lose a click, but cannot leave a pressed UI interaction stuck.</p>
 */
public final class PointerInputQueue {
    public static final int DEFAULT_MAX_QUEUED_EVENTS = 4096;
    public static final int DEFAULT_MAX_PENDING_POINTERS = 64;

    /** Returned when an event was rejected because its pointer was overflow-cancelled. */
    public static final long REJECTED_BY_OVERFLOW = -1L;

    private final ArrayDeque<PointerInputEvent> events = new ArrayDeque<>();
    private final Map<Integer, PointerInputEvent> overflowCancels = new HashMap<>();
    private final Map<Integer, PointerSource> pendingSources = new HashMap<>();
    private final Set<Integer> overflowedPointers = new HashSet<>();
    private final int maxQueuedEvents;
    private final int maxPendingPointers;
    private long nextSequence;

    public PointerInputQueue() {
        this(DEFAULT_MAX_QUEUED_EVENTS, DEFAULT_MAX_PENDING_POINTERS);
    }

    PointerInputQueue(int maxQueuedEvents, int maxPendingPointers) {
        if (maxQueuedEvents < 1) throw new IllegalArgumentException("Queue capacity must be positive");
        if (maxPendingPointers < 1) throw new IllegalArgumentException("Pointer capacity must be positive");
        this.maxQueuedEvents = maxQueuedEvents;
        this.maxPendingPointers = maxPendingPointers;
    }

    /**
     * Enqueues an event. Returns its sequence, or {@link #REJECTED_BY_OVERFLOW}
     * when the pointer has been fail-closed due to queue pressure.
     */
    public synchronized long enqueue(
        PointerInputEvent.Type type,
        int pointerId,
        PointerSource source,
        Optional<Ray3> ray,
        PointerButton button
    ) {
        validate(type, pointerId, source, ray, button);
        if (isOverflowed(pointerId)) return REJECTED_BY_OVERFLOW;
        registerPointer(pointerId, source, type);
        if (events.size() >= maxQueuedEvents) {
            overflow(pointerId, source);
            return REJECTED_BY_OVERFLOW;
        }
        long sequence = nextSequence++;
        events.addLast(new PointerInputEvent(sequence, type, pointerId, source, ray, button));
        return sequence;
    }

    /**
     * Enqueues a movement sample, replacing only an adjacent trailing MOVE for
     * the same pointer/source. If capacity is exhausted, that pointer is
     * cancelled instead of silently accumulating an unbounded backlog.
     */
    public synchronized long enqueueMove(
        int pointerId, PointerSource source, Optional<Ray3> ray
    ) {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(ray, "ray");
        if (pointerId < 0) throw new IllegalArgumentException("Pointer ID must be non-negative");
        if (isOverflowed(pointerId)) return REJECTED_BY_OVERFLOW;
        registerPointer(pointerId, source, PointerInputEvent.Type.MOVE);

        long sequence = nextSequence++;
        PointerInputEvent tail = events.peekLast();
        if (tail != null && tail.type() == PointerInputEvent.Type.MOVE
            && tail.pointerId() == pointerId && tail.source() == source) {
            events.removeLast();
        } else if (events.size() >= maxQueuedEvents) {
            overflow(pointerId, source);
            return REJECTED_BY_OVERFLOW;
        }
        events.addLast(new PointerInputEvent(
            sequence, PointerInputEvent.Type.MOVE, pointerId, source, ray, PointerButton.NONE
        ));
        return sequence;
    }

    /** Removes and returns all queued events and overflow cancellations in sequence order. */
    public synchronized List<PointerInputEvent> drain() {
        if (events.isEmpty() && overflowCancels.isEmpty()) {
            pendingSources.clear();
            overflowedPointers.clear();
            return List.of();
        }
        List<PointerInputEvent> drained = new ArrayList<>(events.size() + overflowCancels.size());
        drained.addAll(events);
        drained.addAll(overflowCancels.values());
        drained.sort(Comparator.comparingLong(PointerInputEvent::sequence));
        events.clear();
        overflowCancels.clear();
        pendingSources.clear();
        overflowedPointers.clear();
        return List.copyOf(drained);
    }

    public synchronized int size() {
        return events.size() + overflowCancels.size();
    }

    public synchronized boolean isEmpty() {
        return events.isEmpty() && overflowCancels.isEmpty();
    }

    private void validate(
        PointerInputEvent.Type type, int pointerId, PointerSource source,
        Optional<Ray3> ray, PointerButton button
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
    }

    private boolean isOverflowed(int pointerId) {
        return overflowedPointers.contains(pointerId);
    }

    private void registerPointer(
        int pointerId, PointerSource source, PointerInputEvent.Type incomingType
    ) {
        PointerSource existing = pendingSources.get(pointerId);
        if (existing != null && existing != source) {
            if (lastPendingType(pointerId) != PointerInputEvent.Type.CANCEL) {
                throw new IllegalStateException("Pointer source changed before its queued stream was cancelled");
            }
            // A queued CANCEL is an explicit stream boundary. Events before it
            // retain their original source; events after it may start a new one.
            pendingSources.put(pointerId, source);
            return;
        }
        if (existing == null) {
            if (pendingSources.size() >= maxPendingPointers) {
                throw new IllegalStateException("Too many pointer streams pending in input queue");
            }
            pendingSources.put(pointerId, source);
        }
    }

    private PointerInputEvent.Type lastPendingType(int pointerId) {
        var iterator = events.descendingIterator();
        while (iterator.hasNext()) {
            PointerInputEvent event = iterator.next();
            if (event.pointerId() == pointerId) return event.type();
        }
        PointerInputEvent overflow = overflowCancels.get(pointerId);
        return overflow == null ? null : overflow.type();
    }

    private void overflow(int pointerId, PointerSource source) {
        events.removeIf(event -> event.pointerId() == pointerId);
        overflowedPointers.add(pointerId);
        long sequence = nextSequence++;
        overflowCancels.put(pointerId, new PointerInputEvent(
            sequence, PointerInputEvent.Type.OVERFLOW_CANCEL, pointerId, source,
            Optional.empty(), PointerButton.NONE
        ));
    }

    /** Immutable pointer input event. */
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

        public enum Type { MOVE, PRESS, RELEASE, CANCEL, OVERFLOW_CANCEL }
    }
}
