package dev.chunkover.lanthanum.core.ui.event;

import dev.chunkover.lanthanum.core.math.Ray3;
import dev.chunkover.lanthanum.core.math.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class PointerInputQueueTest {
    @Test
    void preservesPressAndReleaseThatOccurBeforeDrain() {
        PointerInputQueue queue = new PointerInputQueue();
        Ray3 ray = new Ray3(new Vec3(0, 0, 0), new Vec3(0, 0, -1));

        assertEquals(0, queue.enqueue(
            PointerInputQueue.PointerInputEvent.Type.PRESS, 4, PointerSource.MOUSE,
            Optional.of(ray), PointerButton.PRIMARY
        ));
        assertEquals(1, queue.enqueue(
            PointerInputQueue.PointerInputEvent.Type.RELEASE, 4, PointerSource.MOUSE,
            Optional.of(ray), PointerButton.PRIMARY
        ));

        List<PointerInputQueue.PointerInputEvent> events = queue.drain();
        assertEquals(2, events.size());
        assertEquals(PointerInputQueue.PointerInputEvent.Type.PRESS, events.get(0).type());
        assertEquals(PointerInputQueue.PointerInputEvent.Type.RELEASE, events.get(1).type());
        assertEquals(4, events.get(0).pointerId());
        assertTrue(queue.isEmpty());
    }

    @Test
    void drainsOnlyEventsPresentAtTheTimeOfDrain() {
        PointerInputQueue queue = new PointerInputQueue();
        queue.enqueue(PointerInputQueue.PointerInputEvent.Type.CANCEL, 1,
            PointerSource.TOUCH, Optional.empty(), PointerButton.NONE);

        assertEquals(1, queue.drain().size());
        assertEquals(0, queue.size());
        assertTrue(queue.drain().isEmpty());
    }

    @Test
    void coalescesOnlyAdjacentMovesForTheSamePointerAndSource() {
        PointerInputQueue queue = new PointerInputQueue();
        Ray3 first = new Ray3(new Vec3(0, 0, 0), new Vec3(0, 0, -1));
        Ray3 latest = new Ray3(new Vec3(1, 0, 0), new Vec3(0, 0, -1));

        assertEquals(0, queue.enqueueMove(2, PointerSource.MOUSE, Optional.of(first)));
        assertEquals(1, queue.enqueueMove(2, PointerSource.MOUSE, Optional.of(latest)));
        assertEquals(1, queue.size());

        queue.enqueue(PointerInputQueue.PointerInputEvent.Type.PRESS, 2, PointerSource.MOUSE,
            Optional.of(latest), PointerButton.PRIMARY);
        queue.enqueueMove(2, PointerSource.MOUSE, Optional.of(first));

        List<PointerInputQueue.PointerInputEvent> events = queue.drain();
        assertEquals(3, events.size());
        assertEquals(1, events.get(0).sequence());
        assertEquals(PointerInputQueue.PointerInputEvent.Type.PRESS, events.get(1).type());
        assertEquals(PointerInputQueue.PointerInputEvent.Type.MOVE, events.get(2).type());
        assertEquals(Optional.of(first), events.get(2).ray());
    }

    @Test
    void failsClosedWithOneCancellationWhenDiscreteQueueOverflows() {
        PointerInputQueue queue = new PointerInputQueue(2, 2);
        Ray3 ray = new Ray3(new Vec3(0, 0, 0), new Vec3(0, 0, -1));

        assertEquals(0, queue.enqueue(
            PointerInputQueue.PointerInputEvent.Type.PRESS, 7, PointerSource.MOUSE,
            Optional.of(ray), PointerButton.PRIMARY
        ));
        assertEquals(1, queue.enqueue(
            PointerInputQueue.PointerInputEvent.Type.RELEASE, 7, PointerSource.MOUSE,
            Optional.of(ray), PointerButton.PRIMARY
        ));
        assertEquals(PointerInputQueue.REJECTED_BY_OVERFLOW, queue.enqueue(
            PointerInputQueue.PointerInputEvent.Type.PRESS, 7, PointerSource.MOUSE,
            Optional.of(ray), PointerButton.SECONDARY
        ));
        assertEquals(PointerInputQueue.REJECTED_BY_OVERFLOW, queue.enqueueMove(
            7, PointerSource.MOUSE, Optional.of(ray)
        ));

        List<PointerInputQueue.PointerInputEvent> events = queue.drain();
        assertEquals(1, events.size());
        assertEquals(PointerInputQueue.PointerInputEvent.Type.OVERFLOW_CANCEL, events.get(0).type());
        assertEquals(7, events.get(0).pointerId());
        assertTrue(queue.isEmpty());
    }

    @Test
    void boundsPendingPointerStreams() {
        PointerInputQueue queue = new PointerInputQueue(8, 1);
        queue.enqueueMove(1, PointerSource.MOUSE, Optional.empty());

        assertThrows(IllegalStateException.class, () ->
            queue.enqueueMove(2, PointerSource.MOUSE, Optional.empty())
        );
    }


    @Test
    void permitsSourceReuseOnlyAfterAnExplicitQueuedCancel() {
        PointerInputQueue queue = new PointerInputQueue();
        Ray3 ray = new Ray3(new Vec3(0, 0, 0), new Vec3(0, 0, -1));

        queue.enqueue(PointerInputQueue.PointerInputEvent.Type.PRESS, 9, PointerSource.MOUSE,
            Optional.of(ray), PointerButton.PRIMARY);
        queue.enqueue(PointerInputQueue.PointerInputEvent.Type.CANCEL, 9, PointerSource.MOUSE,
            Optional.empty(), PointerButton.NONE);
        assertDoesNotThrow(() -> queue.enqueue(
            PointerInputQueue.PointerInputEvent.Type.PRESS, 9, PointerSource.PEN,
            Optional.of(ray), PointerButton.PRIMARY
        ));
        assertThrows(IllegalStateException.class, () -> queue.enqueue(
            PointerInputQueue.PointerInputEvent.Type.PRESS, 9, PointerSource.CONTROLLER,
            Optional.of(ray), PointerButton.SECONDARY
        ));

        List<PointerInputQueue.PointerInputEvent> events = queue.drain();
        assertEquals(3, events.size());
        assertEquals(PointerSource.MOUSE, events.get(0).source());
        assertEquals(PointerInputQueue.PointerInputEvent.Type.CANCEL, events.get(1).type());
        assertEquals(PointerSource.PEN, events.get(2).source());
    }

    @Test
    void rejectsInvalidButtonPayloads() {
        PointerInputQueue queue = new PointerInputQueue();
        assertThrows(IllegalArgumentException.class, () -> queue.enqueue(
            PointerInputQueue.PointerInputEvent.Type.PRESS, 0, PointerSource.MOUSE,
            Optional.empty(), PointerButton.NONE
        ));
        assertThrows(IllegalArgumentException.class, () -> queue.enqueue(
            PointerInputQueue.PointerInputEvent.Type.MOVE, 0, PointerSource.MOUSE,
            Optional.empty(), PointerButton.PRIMARY
        ));
        assertThrows(IllegalArgumentException.class, () -> queue.enqueue(
            PointerInputQueue.PointerInputEvent.Type.MOVE, -1, PointerSource.MOUSE,
            Optional.empty(), PointerButton.NONE
        ));
    }
}
