package dev.chunkover.lanthanum.api.client.render;

import net.minecraft.client.texture.TextureWithSampler;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceId;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import java.util.Objects;

/**
 * Resolves stable Lanthanum resource identifiers through Minecraft's texture manager.
 *
 * <p>The returned handle is owned by Minecraft. Call this from the render submission
 * phase, use its texture view and sampler for deferred rendering, and never close it.
 * Minecraft's texture manager owns asynchronous loading, resource reload, and GPU
 * resource retirement.</p>
 */
public final class UiTextureResolver {
    private UiTextureResolver() {
    }

    /**
     * Resolves an identifier to Minecraft's current texture handle.
     *
     * <p>If the resource is not available, Minecraft supplies its missing texture.
     * This method does not transfer ownership of the returned handle.</p>
     */
    public static TextureWithSampler resolve(RenderResourceId resourceId) {
        Objects.requireNonNull(resourceId, "resourceId");
        Identifier identifier = Identifier.fromNamespaceAndPath(
            resourceId.namespace(), resourceId.path()
        );
        return Minecraft.getInstance().getTextureManager().getTexture(identifier);
    }

    /** Convenience overload for namespace:path identifiers. */
    public static TextureWithSampler resolve(String resourceId) {
        return resolve(RenderResourceId.parse(resourceId));
    }
}
