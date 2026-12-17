package dev.chunkover.lanthanum.api.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.device.GpuDevice;
import dev.chunkover.lanthanum.core.render.resource.BufferDescriptor;
import dev.chunkover.lanthanum.core.render.resource.BufferUpload;
import dev.chunkover.lanthanum.core.render.resource.BufferUsage;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceId;

import java.nio.ByteBuffer;
import java.util.Objects;

/**
 * Owns a Lanthanum-managed Minecraft GPU buffer.
 *
 * <p>Allocation, upload, slice access, and retirement scheduling must happen
 * on Minecraft's render thread. Native destruction is fence-deferred.</p>
 */
public final class GpuBufferResource implements AutoCloseable {
    private final BufferDescriptor descriptor;
    private final GpuDevice ownerDevice;
    private final GpuBuffer buffer;
    private boolean closed;

    private GpuBufferResource(BufferDescriptor descriptor, GpuDevice ownerDevice, GpuBuffer buffer) {
        this.descriptor = descriptor;
        this.ownerDevice = ownerDevice;
        this.buffer = buffer;
    }

    public static GpuBufferResource create(BufferDescriptor descriptor) {
        Objects.requireNonNull(descriptor, "descriptor");
        RenderSystem.assertOnRenderThread();
        int usage = 0;
        if (descriptor.hasUsage(BufferUsage.VERTEX)) usage |= GpuBuffer.USAGE_VERTEX;
        if (descriptor.hasUsage(BufferUsage.INDEX)) usage |= GpuBuffer.USAGE_INDEX;
        if (descriptor.hasUsage(BufferUsage.UNIFORM)) usage |= GpuBuffer.USAGE_UNIFORM;
        if (descriptor.hasUsage(BufferUsage.INDIRECT)) usage |= GpuBuffer.USAGE_INDIRECT_PARAMETERS;
        if (descriptor.hasUsage(BufferUsage.COPY_SOURCE)) usage |= GpuBuffer.USAGE_COPY_SRC;
        if (descriptor.hasUsage(BufferUsage.COPY_DESTINATION)) usage |= GpuBuffer.USAGE_COPY_DST;

        GpuDevice device = RenderSystem.getDevice();
        GpuBuffer nativeBuffer = device.createBuffer(
            () -> "lanthanum:" + descriptor.id(),
            usage,
            descriptor.sizeBytes()
        );
        return new GpuBufferResource(descriptor, device, nativeBuffer);
    }

    public RenderResourceId id() {
        return descriptor.id();
    }

    public BufferDescriptor descriptor() {
        return descriptor;
    }

    /**
     * Returns a borrowed slice covering the full buffer.
     *
     * <p>The slice is valid only while this resource remains open and its
     * owning device remains active. Do not retain it across close or device
     * replacement, or close it independently.</p>
     */
    public GpuBufferSlice slice() {
        ensureOpen();
        return buffer.slice();
    }

    /**
     * Returns a borrowed native buffer for direct RenderPearl binding.
     *
     * <p>The returned handle is valid only while this wrapper remains open and
     * its owning GPU device remains active. Do not retain it beyond the
     * wrapper's lifetime, close it independently, or use it after device
     * replacement. Calls made through the raw handle bypass this wrapper's
     * lifetime and device checks.</p>
     */
    public GpuBuffer nativeBuffer() {
        ensureOpen();
        return buffer;
    }

    /**
     * Returns a borrowed slice of this buffer.
     *
     * <p>The slice is valid only while this resource remains open and its
     * owning device remains active. Do not retain it across close or device
     * replacement, or close it independently.</p>
     */
    public GpuBufferSlice slice(long offsetBytes, long sizeBytes) {
        ensureOpen();
        return buffer.slice(offsetBytes, sizeBytes);
    }

    /** Queues a byte-range update on Minecraft's shared device command encoder. */
    public void upload(BufferUpload upload) {
        Objects.requireNonNull(upload, "upload");
        RenderSystem.assertOnRenderThread();
        ensureOpen();
        upload.validateAgainst(descriptor);

        ByteBuffer source = upload.data();
        ByteBuffer staging = ByteBuffer.allocateDirect(source.remaining());
        staging.put(source).flip();

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.writeToBuffer(buffer.slice(upload.offsetBytes(), upload.sizeBytes()), staging);
    }

    @Override
    public void close() {
        RenderSystem.assertOnRenderThread();
        if (closed) return;
        GpuResourceRetirementQueue.retire(ownerDevice, buffer::close);
        closed = true;
    }

    private void ensureOpen() {
        RenderSystem.assertOnRenderThread();
        if (RenderSystem.getDevice() != ownerDevice) {
            throw new IllegalStateException(
                "GPU buffer belongs to a different device: " + descriptor.id()
            );
        }
        if (closed || buffer.isClosed()) {
            throw new IllegalStateException("GPU buffer resource is closed: " + descriptor.id());
        }
    }
}
