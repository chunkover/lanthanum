package dev.chunkover.lanthanum.api.client.render;

import dev.chunkover.lanthanum.core.render.resource.RenderResourceId;
import dev.chunkover.lanthanum.core.render.resource.ShaderDescriptor;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.io.StringWriter;
import java.util.Objects;

/**
 * Loads shader source through Minecraft's active resource manager.
 *
 * <p>The resource manager is supplied by the caller so resource-pack reloads
 * naturally use the current resource stack. This class performs deterministic
 * define injection but deliberately leaves language-specific compilation and
 * pipeline registration to Minecraft's renderer or a native extension.</p>
 */
public final class ShaderSourceResolver {
    private ShaderSourceResolver() {
    }

    /**
     * Resolves a shader declaration to source text using the active resource
     * pack stack. Defines are injected in the descriptor's deterministic order.
     *
     * @throws IOException if the source cannot be read
     * @throws IllegalArgumentException if the source resource is missing
     */
    public static ResolvedShaderSource resolve(
        ShaderDescriptor descriptor,
        ResourceManager resourceManager
    ) throws IOException {
        Objects.requireNonNull(descriptor, "descriptor");
        Objects.requireNonNull(resourceManager, "resourceManager");

        RenderResourceId sourceId = descriptor.source();
        Identifier identifier = Identifier.fromNamespaceAndPath(
            sourceId.namespace(), sourceId.path()
        );
        Resource resource = resourceManager.getResource(identifier).orElseThrow(
            () -> new IllegalArgumentException("Shader source resource was not found: " + sourceId)
        );

        StringWriter output = new StringWriter();
        try (var reader = resource.openAsReader()) {
            reader.transferTo(output);
        }
        String source = stripBom(output.toString());
        return new ResolvedShaderSource(
            descriptor.id(),
            sourceId,
            descriptor.stage(),
            descriptor.entryPoint(),
            injectDefines(source, descriptor)
        );
    }

    private static String injectDefines(String source, ShaderDescriptor descriptor) {
        if (descriptor.defines().isEmpty()) return source;

        StringBuilder block = new StringBuilder();
        descriptor.defines().forEach((name, value) -> {
            if (value.indexOf('\\n') >= 0 || value.indexOf('\\r') >= 0) {
                throw new IllegalArgumentException(
                    "Shader define value must be a single line: " + name
                );
            }
            block.append("#define ").append(name);
            if (!value.isEmpty()) block.append(' ').append(value);
            block.append('\\n');
        });

        int versionStart = source.startsWith("#version") ? 0 : -1;
        if (versionStart >= 0) {
            int lineEnd = source.indexOf('\\n', versionStart);
            if (lineEnd < 0) return source + "\\n" + block;
            return source.substring(0, lineEnd + 1) + block
                + source.substring(lineEnd + 1);
        }
        return block + source;
    }

    private static String stripBom(String source) {
        return source.startsWith("\\uFEFF") ? source.substring(1) : source;
    }

    /** Immutable source prepared for a backend-specific compilation path. */
    public record ResolvedShaderSource(
        RenderResourceId shaderId,
        RenderResourceId sourceId,
        ShaderDescriptor.Stage stage,
        String entryPoint,
        String source
    ) {
        public ResolvedShaderSource {
            Objects.requireNonNull(shaderId, "shaderId");
            Objects.requireNonNull(sourceId, "sourceId");
            Objects.requireNonNull(stage, "stage");
            Objects.requireNonNull(entryPoint, "entryPoint");
            Objects.requireNonNull(source, "source");
        }
    }
}
