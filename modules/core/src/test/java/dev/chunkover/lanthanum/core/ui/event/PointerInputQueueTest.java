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
