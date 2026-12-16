package dev.chunkover.lanthanum.core.render.resource;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Stable, backend-neutral identity for a renderer-owned resource.
 *
 * <p>The identifier is deliberately independent of Minecraft's
 * {@code ResourceLocation} and of any GPU object. The loader adapter resolves
 * it to a platform resource and owns that resource's lifetime.</p>
 */
public record RenderResourceId(String namespace, String path) {
    private static final Pattern NAMESPACE = Pattern.compile("[a-z0-9_.-]+");
    private static final Pattern PATH = Pattern.compile("[a-z0-9_./-]+");

    public RenderResourceId {
        Objects.requireNonNull(namespace, "namespace");
        Objects.requireNonNull(path, "path");
        if (!NAMESPACE.matcher(namespace).matches()) {
            throw new IllegalArgumentException("Invalid resource namespace: " + namespace);
        }
        if (!PATH.matcher(path).matches() || path.startsWith("/") || path.endsWith("/")
                || path.contains("//") || hasParentSegment(path)) {
            throw new IllegalArgumentException("Invalid resource path: " + path);
        }
    }

    public static RenderResourceId parse(String value) {
        Objects.requireNonNull(value, "value");
        int separator = value.indexOf(':');
        if (separator <= 0 || separator != value.lastIndexOf(':')
                || separator == value.length() - 1) {
            throw new IllegalArgumentException("Resource ID must use namespace:path syntax");
        }
        return new RenderResourceId(value.substring(0, separator), value.substring(separator + 1));
    }

    @Override
    public String toString() {
        return namespace + ":" + path;
    }

    private static boolean hasParentSegment(String path) {
        for (String segment : path.split("/")) {
            if (segment.equals("..") || segment.equals(".")) return true;
        }
        return false;
    }
}
