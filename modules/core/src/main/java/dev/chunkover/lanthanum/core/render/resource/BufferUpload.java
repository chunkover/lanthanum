package dev.chunkover.lanthanum.core.render.resource;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Immutable byte-range update for a declared GPU buffer.
 *
 * <p>The source bytes are copied on construction so updates can safely be
 * prepared away from the render thread. A backend performs the actual transfer.</p>
 */
public final class BufferUpload {
    private final RenderResourceId buffer;
    private final long offsetBytes;
    private final byte[] bytes;

    public BufferUpload(RenderResourceId buffer, long offsetBytes, ByteBuffer data) {
        this.buffer = Objects.requireNonNull(buffer, "buffer");
        Objects.requireNonNull(data, "data");
        if (offsetBytes < 0) throw new IllegalArgumentException("Buffer offset must not be negative");
        if (!data.hasRemaining()) throw new IllegalArgumentException("Buffer upload must not be empty");
        this.offsetBytes = offsetBytes;
        this.bytes = new byte[data.remaining()];
        data.slice().get(this.bytes);
    }

    public RenderResourceId buffer() { return buffer; }
    public long offsetBytes() { return offsetBytes; }
    public int sizeBytes() { return bytes.length; }

    /** Returns an independent read-only view over the immutable upload bytes. */
    public ByteBuffer data() {
        return ByteBuffer.wrap(bytes).asReadOnlyBuffer();
    }


    /**
     * Appends an upload while compacting every overlapping or adjacent range.
     * The resulting journal preserves the final byte contents and is bounded
     * by the number of disjoint written ranges rather than update frequency.
     */
    public static void appendCompacted(List<BufferUpload> journal, BufferUpload next) {
        Objects.requireNonNull(journal, "journal");
        Objects.requireNonNull(next, "next");
        long start = next.offsetBytes;
        long end = Math.addExact(start, next.bytes.length);
        List<BufferUpload> merged = new ArrayList<>();
        boolean expanded;
        do {
            expanded = false;
            for (BufferUpload existing : journal) {
                if (!existing.buffer.equals(next.buffer)) {
                    throw new IllegalArgumentException("Replay journal contains a different buffer ID");
                }
                if (merged.contains(existing)) continue;
                long existingStart = existing.offsetBytes;
                long existingEnd = Math.addExact(existingStart, existing.bytes.length);
                if (existingStart <= end && existingEnd >= start) {
                    merged.add(existing);
                    long newStart = Math.min(start, existingStart);
                    long newEnd = Math.max(end, existingEnd);
                    if (newStart != start || newEnd != end) expanded = true;
                    start = newStart;
                    end = newEnd;
                }
            }
        } while (expanded);

        if (merged.isEmpty()) {
            journal.add(next);
            return;
        }
        byte[] combined = new byte[Math.toIntExact(end - start)];
        for (BufferUpload existing : journal) {
            if (merged.contains(existing)) {
                System.arraycopy(existing.bytes, 0, combined,
                    Math.toIntExact(existing.offsetBytes - start), existing.bytes.length);
            }
        }
        System.arraycopy(next.bytes, 0, combined,
            Math.toIntExact(next.offsetBytes - start), next.bytes.length);
        journal.removeAll(merged);
        journal.add(new BufferUpload(next.buffer, start, ByteBuffer.wrap(combined)));
    }

    public void validateAgainst(BufferDescriptor descriptor) {
        Objects.requireNonNull(descriptor, "descriptor");
        if (!buffer.equals(descriptor.id())) {
            throw new IllegalArgumentException("Upload target does not match buffer descriptor");
        }
        if (!descriptor.hasUsage(BufferUsage.COPY_DESTINATION)) {
            throw new IllegalArgumentException("Buffer does not declare COPY_DESTINATION usage");
        }
        if (offsetBytes > descriptor.sizeBytes() - bytes.length) {
            throw new IllegalArgumentException("Upload range exceeds the declared buffer size");
        }
    }
}
