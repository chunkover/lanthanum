package dev.chunkover.lanthanum.api.client.render;

import dev.chunkover.lanthanum.core.render.resource.RenderPipelineDescriptor;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceDescriptor;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceId;
import dev.chunkover.lanthanum.core.render.resource.ShaderDescriptor;
import dev.chunkover.lanthanum.core.render.resource.ShaderSourcePreprocessor;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.io.StringWriter;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** Resolves shader declarations through Minecraft's active resource manager. */
public final class ShaderSourceResolver {
    private ShaderSourceResolver() {
    }

    public static ResolvedShaderSource resolve(
        ShaderDescriptor descriptor,
        ResourceManager resourceManager
    ) throws IOException {
        Objects.requireNonNull(descriptor, "descriptor");
        Objects.requireNonNull(resourceManager, "resourceManager");
        RenderResourceId sourceId = descriptor.source();
        Identifier identifier = shaderResourceIdentifier(sourceId, descriptor.stage());
        Resource resource = resourceManager.getResource(identifier).orElseThrow(
            () -> new IllegalArgumentException(
                "Shader source resource was not found: " + identifier + " (declared as " + sourceId + ")"
            )
        );
        StringWriter output = new StringWriter();
        try (var reader = resource.openAsReader()) {
            reader.transferTo(output);
        }
        String source = output.toString();
        if (source.startsWith("\uFEFF")) source = source.substring(1);
        return new ResolvedShaderSource(
            descriptor.id(), sourceId, descriptor.stage(), descriptor.entryPoint(), descriptor.defines(),
            ShaderSourcePreprocessor.injectDefines(source, descriptor.defines())
        );
    }

    /**
     * Resolves both stages from one catalog descriptor collection. Stage and
     * reference validation completes before either source is loaded.
     */
    public static ResolvedPipelineShaders resolvePipeline(
        RenderPipelineDescriptor pipeline,
        Collection<? extends RenderResourceDescriptor> descriptors,
        ResourceManager resourceManager
    ) throws IOException {
        Objects.requireNonNull(pipeline, "pipeline");
        Objects.requireNonNull(descriptors, "descriptors");
        Objects.requireNonNull(resourceManager, "resourceManager");
        Map<RenderResourceId, ShaderDescriptor> shaders = new HashMap<>();
        for (RenderResourceDescriptor descriptor : descriptors) {
            if (descriptor instanceof ShaderDescriptor shader
                && shaders.putIfAbsent(shader.id(), shader) != null) {
                throw new IllegalArgumentException("Duplicate shader descriptor: " + shader.id());
            }
        }
        ShaderDescriptor vertex = requireStage(
            shaders, pipeline.vertexShader(), ShaderDescriptor.Stage.VERTEX, pipeline.id()
        );
        ShaderDescriptor fragment = requireStage(
            shaders, pipeline.fragmentShader(), ShaderDescriptor.Stage.FRAGMENT, pipeline.id()
        );
        return new ResolvedPipelineShaders(
            pipeline.id(), resolve(vertex, resourceManager), resolve(fragment, resourceManager)
        );
    }

    private static ShaderDescriptor requireStage(
        Map<RenderResourceId, ShaderDescriptor> shaders,
        RenderResourceId shaderId,
        ShaderDescriptor.Stage expected,
        RenderResourceId pipelineId
    ) {
        ShaderDescriptor shader = shaders.get(shaderId);
        if (shader == null) {
            throw new IllegalArgumentException("Pipeline " + pipelineId + " references missing shader " + shaderId);
        }
        if (shader.stage() != expected) {
            throw new IllegalArgumentException(
                "Pipeline " + pipelineId + " expects " + expected + " shader " + shaderId
                    + " but found " + shader.stage()
            );
        }
        return shader;
    }

    /**
     * Minecraft 26.4 identifies core shader programs without their file
     * extension. The active resource stack stores the actual stage source at
     * assets/<namespace>/shaders/<path>.vsh or .fsh.
     */
    private static Identifier shaderResourceIdentifier(
        RenderResourceId sourceId,
        ShaderDescriptor.Stage stage
    ) {
        String extension = switch (stage) {
            case VERTEX -> ".vsh";
            case FRAGMENT -> ".fsh";
            default -> throw new IllegalArgumentException(
                "Minecraft render pipelines only support vertex and fragment stages: " + stage
            );
        };
        return Identifier.fromNamespaceAndPath(
            sourceId.namespace(),
            "shaders/" + sourceId.path() + extension
        );
    }

    public record ResolvedShaderSource(
        RenderResourceId shaderId,
        RenderResourceId sourceId,
        ShaderDescriptor.Stage stage,
        String entryPoint,
        Map<String, String> defines,
        String source
    ) {
        public ResolvedShaderSource {
            Objects.requireNonNull(shaderId, "shaderId");
            Objects.requireNonNull(sourceId, "sourceId");
            Objects.requireNonNull(stage, "stage");
            Objects.requireNonNull(entryPoint, "entryPoint");
            Objects.requireNonNull(defines, "defines");
            defines = Collections.unmodifiableMap(new LinkedHashMap<>(defines));
            Objects.requireNonNull(source, "source");
        }
    }

    public record ResolvedPipelineShaders(
        RenderResourceId pipelineId,
        ResolvedShaderSource vertex,
        ResolvedShaderSource fragment
    ) {
        public ResolvedPipelineShaders {
            Objects.requireNonNull(pipelineId, "pipelineId");
            Objects.requireNonNull(vertex, "vertex");
            Objects.requireNonNull(fragment, "fragment");
            if (vertex.stage() != ShaderDescriptor.Stage.VERTEX) {
                throw new IllegalArgumentException("Vertex source has the wrong stage");
            }
            if (fragment.stage() != ShaderDescriptor.Stage.FRAGMENT) {
                throw new IllegalArgumentException("Fragment source has the wrong stage");
            }
        }
    }
}
