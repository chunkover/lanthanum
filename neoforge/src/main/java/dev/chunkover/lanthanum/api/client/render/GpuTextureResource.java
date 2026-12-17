package dev.chunkover.lanthanum.api.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceId;
import dev.chunkover.lanthanum.core.render.resource.TextureDescriptor;
import dev.chunkover.lanthanum.core.render.resource.TextureFormat;
import dev.chunkover.lanthanum.core.render.resource.TextureSampling;
import dev.chunkover.lanthanum.core.render.resource.TextureUpload;
import dev.chunkover.lanthanum.core.render.resource.TextureUsage;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Objects;
import java.util.OptionalDouble;

/**
 * Owns one Lanthanum-managed Minecraft GPU texture, its view, and its sampler.
 *
 * <p>All methods that touch GPU state must be called on Minecraft's render
 * thread. Unlike {@link UiTextureResolver}, this class owns its allocations:
 * callers must close the resource when it is no longer needed.</p>
 *
 * <p>Minecraft 26.4's RenderPearl API exposes clamp-to-edge and repeat address
 * modes. A mirrored-repeat declaration is rejected rather than silently changed.</p>
 */
public final class GpuTextureResource implements AutoCloseable {
    private final TextureDescriptor descriptor;
    private final GpuDevice ownerDevice;
    private final GpuTexture texture;
    private final GpuTextureView textureView;
    private final GpuSampler sampler;
    private boolean closed;

    private GpuTextureResource(TextureDescriptor descriptor, GpuDevice ownerDevice,
                               GpuTexture texture, GpuTextureView textureView, GpuSampler sampler) {
        this.descriptor = descriptor;
        this.ownerDevice = ownerDevice;
        this.texture = texture;
        this.textureView = textureView;
        this.sampler = sampler;
    }

    /** Allocates the native texture, full-mip view, and sampling state. */
    public static GpuTextureResource create(TextureDescriptor descriptor) {
        Objects.requireNonNull(descriptor, "descriptor");
        RenderSystem.assertOnRenderThread();
        GpuDevice device = RenderSystem.getDevice();

        int mipLevels = mipLevels(descriptor);
        int usage = 0;
        if (descriptor.hasUsage(TextureUsage.SAMPLED)) usage |= GpuTexture.USAGE_TEXTURE_BINDING;
        if (descriptor.hasUsage(TextureUsage.COPY_DESTINATION)) usage |= GpuTexture.USAGE_COPY_DST;
        if (descriptor.hasUsage(TextureUsage.COPY_SOURCE)) usage |= GpuTexture.USAGE_COPY_SRC;
        if (descriptor.hasUsage(TextureUsage.RENDER_ATTACHMENT)) usage |= GpuTexture.USAGE_RENDER_ATTACHMENT;

        GpuTexture texture = null;
        GpuTextureView view = null;
        GpuSampler sampler = null;
        try {
            texture = device.createTexture(
                "lanthanum:" + descriptor.id(),
                usage,
                nativeFormat(descriptor.format()),
                descriptor.width(),
                descriptor.height(),
                1,
                mipLevels
            );
            view = device.createTextureView(texture);
            if (descriptor.hasUsage(TextureUsage.SAMPLED)) {
                sampler = device.createSampler(
                    nativeAddressMode(descriptor.sampling().addressU()),
                    nativeAddressMode(descriptor.sampling().addressV()),
                    nativeFilter(descriptor.sampling().minification()),
                    nativeFilter(descriptor.sampling().magnification()),
                    1,
                    descriptor.mipmapped()
                        ? OptionalDouble.of(mipLevels - 1)
                        : OptionalDouble.empty()
                );
            }
            return new GpuTextureResource(descriptor, device, texture, view, sampler);
        } catch (RuntimeException | Error failure) {
            closeQuietly(sampler);
            closeQuietly(view);
            closeQuietly(texture);
            throw failure;
        }
    }

    public RenderResourceId id() {
        return descriptor.id();
    }

    public TextureDescriptor descriptor() {
        return descriptor;
    }

    /**
     * Returns a borrowed native texture view for pipeline binding.
     *
     * <p>The view is owned by this resource, not by the caller. It is valid
     * only while this wrapper remains open and its owning GPU device remains
     * active. Do not retain it beyond the wrapper's lifetime, close it
     * independently, or use it after device replacement. Raw-handle use
     * bypasses this wrapper's lifetime and device checks.</p>
     */
    public GpuTextureView textureView() {
        ensureOpen();
        return textureView;
    }

    /**
     * Returns a borrowed native sampler for pipeline binding.
     *
     * <p>The sampler is owned by this resource, not by the caller. It is
     * valid only while this wrapper remains open and its owning GPU device
     * remains active. Do not retain it beyond the wrapper's lifetime, close
     * it independently, or use it after device replacement. Raw-handle use
     * bypasses this wrapper's lifetime and device checks.</p>
     */
    public GpuSampler sampler() {
        ensureOpen();
        if (sampler == null) {
            throw new IllegalStateException(
                "Texture was not declared for sampled usage: " + descriptor.id()
            );
        }
        return sampler;
    }

    /** Uploads a tightly packed or row-padded pixel region into this texture. */
    public void upload(TextureUpload upload) {
        Objects.requireNonNull(upload, "upload");
        RenderSystem.assertOnRenderThread();
        ensureOpen();
        upload.validateAgainst(descriptor);

        int tightRowBytes = Math.multiplyExact(upload.width(), bytesPerPixel(upload.format()));
        int totalBytes = Math.multiplyExact(tightRowBytes, upload.height());
        ByteBuffer packed = ByteBuffer.allocateDirect(totalBytes).order(ByteOrder.nativeOrder());
        ByteBuffer source = upload.pixelBytes();
        int sourceLimit = source.limit();
        for (int row = 0; row < upload.height(); row++) {
            int rowStart = Math.multiplyExact(row, upload.rowStrideBytes());
            source.position(rowStart);
            source.limit(Math.addExact(rowStart, tightRowBytes));
            packed.put(source);
            source.limit(sourceLimit);
        }
        packed.flip();

        // RenderPearl returns the device's shared encoder. Minecraft owns the
        // frame submission boundary, so this method must not submit it itself.
        CommandEncoder encoder = device().createCommandEncoder();
        encoder.writeToTexture(
            texture,
            packed,
            upload.mipLevel(),
            0,
            upload.x(),
            upload.y(),
            upload.width(),
            upload.height()
        );
    }

    /**
     * Schedules this allocation for retirement after all commands already
     * recorded in Minecraft's current device encoder have completed.
     *
     * <p>The handle becomes unusable immediately. Native objects are closed
     * later by {@link #collectRetiredResources()} after its GPU fence signals.</p>
     */
    @Override
    public void close() {
        RenderSystem.assertOnRenderThread();
        if (closed) return;
        GpuResourceRetirementQueue.retire(ownerDevice, this::closeNative);
        closed = true;
    }

    /**
     * Polls pending GPU retirements. Loader frame-extraction hooks call this
     * once per frame; applications normally do not need to call it.
     */
    public static void collectRetiredResources() {
        RenderSystem.assertOnRenderThread();
        GpuResourceRetirementQueue.collect();
    }

    /**
     * Performs a non-blocking final retirement pass before Minecraft destroys
     * its GPU device. Resources whose fences have not already signaled are
     * left to device teardown; shutdown must never wait for a submission that
     * Minecraft may no longer produce.
     */
    public static void shutdownRetiredResources() {
        RenderSystem.assertOnRenderThread();
        GpuResourceRetirementQueue.shutdown();
    }

    /**
     * @deprecated Use {@link #shutdownRetiredResources()}.
     */
    @Deprecated
    public static void drainRetiredResources() {
        shutdownRetiredResources();
    }

    private void closeNative() {
        RuntimeException failure = null;
        failure = closeCollecting(sampler, failure);
        failure = closeCollecting(textureView, failure);
        failure = closeCollecting(texture, failure);
        if (failure != null) throw failure;
    }

    private GpuDevice device() {
        ensureOpen();
        return ownerDevice;
    }

    private void ensureOpen() {
        RenderSystem.assertOnRenderThread();
        if (RenderSystem.getDevice() != ownerDevice) {
            throw new IllegalStateException(
                "GPU texture belongs to a different device: " + descriptor.id()
            );
        }
        if (closed || texture.isClosed() || textureView.isClosed()
            || (sampler != null && sampler.isClosed())) {
            throw new IllegalStateException("GPU texture resource is closed: " + descriptor.id());
        }
    }

    private static int mipLevels(TextureDescriptor descriptor) {
        return descriptor.mipmapped()
            ? 32 - Integer.numberOfLeadingZeros(Math.max(descriptor.width(), descriptor.height()))
            : 1;
    }

    private static GpuFormat nativeFormat(TextureFormat format) {
        return switch (format) {
            case R8 -> GpuFormat.R8_UNORM;
            case RGBA8 -> GpuFormat.RGBA8_UNORM;
            case RGBA16_FLOAT -> GpuFormat.RGBA16_FLOAT;
            case DEPTH32_FLOAT -> GpuFormat.D32_FLOAT;
        };
    }

    private static AddressMode nativeAddressMode(TextureSampling.AddressMode mode) {
        return switch (mode) {
            case CLAMP_TO_EDGE -> AddressMode.CLAMP_TO_EDGE;
            case REPEAT -> AddressMode.REPEAT;
            case MIRRORED_REPEAT -> throw new UnsupportedOperationException(
                "Minecraft 26.4 does not expose mirrored-repeat sampler addressing"
            );
        };
    }

    private static FilterMode nativeFilter(TextureSampling.Filter filter) {
        return switch (filter) {
            case NEAREST -> FilterMode.NEAREST;
            case LINEAR -> FilterMode.LINEAR;
        };
    }

    private static int bytesPerPixel(TextureFormat format) {
        return switch (format) {
            case R8 -> 1;
            case RGBA8, DEPTH32_FLOAT -> 4;
            case RGBA16_FLOAT -> 8;
        };
    }

    private static void closeQuietly(AutoCloseable resource) {
        if (resource == null) return;
        try {
            resource.close();
        } catch (Exception ignored) {
            // Preserve the original allocation failure.
        }
    }

    private static RuntimeException closeCollecting(AutoCloseable resource,
                                                    RuntimeException previous) {
        if (resource == null) return previous;
        try {
            resource.close();
        } catch (Exception exception) {
            if (previous == null) {
                return new IllegalStateException("Failed to retire GPU texture resource", exception);
            }
            previous.addSuppressed(exception);
        }
        return previous;
    }
}
