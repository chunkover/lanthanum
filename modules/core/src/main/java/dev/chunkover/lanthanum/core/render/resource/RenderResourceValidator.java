package dev.chunkover.lanthanum.core.render.resource;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Validates cross-resource references before a loader attempts GPU realization.
 * Validation is deterministic and never performs graphics or I/O operations.
 */
public final class RenderResourceValidator {
    private RenderResourceValidator() {}

    public static List<RenderResourceValidationIssue> validate(
        RenderResourceCatalog.Snapshot snapshot
    ) {
        Objects.requireNonNull(snapshot, "snapshot");
        List<RenderResourceValidationIssue> issues = new ArrayList<>();

        for (RenderResourceDescriptor descriptor : snapshot.descriptors()) {
            if (descriptor instanceof RenderPipelineDescriptor pipeline) {
                validateShader(snapshot, pipeline.id(), pipeline.vertexShader(),
                    ShaderDescriptor.Stage.VERTEX, "vertex shader", issues);
                validateShader(snapshot, pipeline.id(), pipeline.fragmentShader(),
                    ShaderDescriptor.Stage.FRAGMENT, "fragment shader", issues);
                pipeline.vertexLayout().ifPresent(layoutId -> {
                    RenderResourceDescriptor layout = snapshot.find(layoutId).orElse(null);
                    if (!(layout instanceof VertexLayoutDescriptor)) {
                        issues.add(new RenderResourceValidationIssue(pipeline.id(),
                            "pipeline.vertex_layout.missing_or_wrong_type",
                            "Pipeline vertex layout is missing or is not a vertex layout descriptor: " + layoutId));
                    }
                });
            } else if (descriptor instanceof MaterialDescriptor material) {
                RenderResourceDescriptor pipeline = snapshot.find(material.pipeline()).orElse(null);
                if (!(pipeline instanceof RenderPipelineDescriptor)) {
                    issues.add(new RenderResourceValidationIssue(material.id(),
                        "material.pipeline.missing_or_wrong_type",
                        "Material pipeline is missing or is not a render pipeline: " + material.pipeline()));
                }
                for (MaterialDescriptor.TextureBinding binding : material.textures()) {
                    RenderResourceDescriptor texture = snapshot.find(binding.texture()).orElse(null);
                    if (!(texture instanceof TextureDescriptor)) {
                        issues.add(new RenderResourceValidationIssue(material.id(),
                            "material.texture.missing_or_wrong_type",
                            "Texture slot '" + binding.slot()
                                + "' references a missing or non-texture resource: " + binding.texture()));
                    }
                }
            }
        }
        return List.copyOf(issues);
    }

    private static void validateShader(
        RenderResourceCatalog.Snapshot snapshot,
        RenderResourceId owner,
        RenderResourceId shaderId,
        ShaderDescriptor.Stage expectedStage,
        String label,
        List<RenderResourceValidationIssue> issues
    ) {
        RenderResourceDescriptor descriptor = snapshot.find(shaderId).orElse(null);
        if (!(descriptor instanceof ShaderDescriptor shader)) {
            issues.add(new RenderResourceValidationIssue(owner,
                "pipeline.shader.missing_or_wrong_type",
                "Pipeline " + label + " is missing or is not a shader descriptor: " + shaderId));
        } else if (shader.stage() != expectedStage) {
            issues.add(new RenderResourceValidationIssue(owner,
                "pipeline.shader.stage_mismatch",
                "Pipeline " + label + " has stage " + shader.stage()
                    + " instead of " + expectedStage + ": " + shaderId));
        }
    }
}
