package dev.chunkover.lanthanum.core.render.resource;

import java.nio.ByteBuffer;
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
