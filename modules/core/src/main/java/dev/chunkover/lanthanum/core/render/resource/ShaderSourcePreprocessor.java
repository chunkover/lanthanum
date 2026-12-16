package dev.chunkover.lanthanum.core.render.resource;

import java.util.Map;
import java.util.Objects;

/**
 * Applies portable preprocessor defines to GLSL-like shader source.
 *
 * <p>This helper only performs textual define injection. It does not parse,
 * validate, compile, or translate the shader language. A backend using a
 * different source language should bypass it and consume the original source.</p>
 */
public final class ShaderSourcePreprocessor {
    private ShaderSourcePreprocessor() {
    }

    /**
     * Injects defines in map iteration order, preserving an initial GLSL
     * {@code #version} directive as the first preprocessor directive.
     */
    public static String injectDefines(String source, Map<String, String> defines) {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(defines, "defines");
        if (defines.isEmpty()) return source;

        StringBuilder block = new StringBuilder();
        defines.forEach((name, value) -> {
            Objects.requireNonNull(name, "define name");
            Objects.requireNonNull(value, "define value");
            if (!name.matches("[A-Za-z_][A-Za-z0-9_]*")) {
                throw new IllegalArgumentException("Invalid shader define name: " + name);
            }
            if (value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0) {
                throw new IllegalArgumentException("Shader define value must be a single line: " + name);
            }
            block.append("#define ").append(name);
            if (!value.isEmpty()) block.append(' ').append(value);
            block.append('\n');
        });

        int versionEnd = initialVersionDirectiveEnd(source);
        if (versionEnd < 0) return block + source;
        return source.substring(0, versionEnd) + block + source.substring(versionEnd);
    }

    /**
     * Returns the position immediately after an initial #version line, or -1.
     * Whitespace and comments before the directive are permitted by GLSL.
     */
    private static int initialVersionDirectiveEnd(String source) {
        int cursor = 0;
        while (cursor < source.length()) {
            while (cursor < source.length() && Character.isWhitespace(source.charAt(cursor))) {
                cursor++;
            }
            if (source.startsWith("//", cursor)) {
                int newline = source.indexOf('\n', cursor + 2);
                if (newline < 0) return -1;
                cursor = newline + 1;
                continue;
            }
            if (source.startsWith("/*", cursor)) {
                int end = source.indexOf("*/", cursor + 2);
                if (end < 0) return -1;
                cursor = end + 2;
                continue;
            }
            break;
        }

        if (cursor >= source.length() || source.charAt(cursor) != '#') return -1;
        cursor++;
        while (cursor < source.length() && Character.isWhitespace(source.charAt(cursor))
            && source.charAt(cursor) != '\n' && source.charAt(cursor) != '\r') {
            cursor++;
        }
        if (!source.startsWith("version", cursor)) return -1;
        int afterName = cursor + "version".length();
        if (afterName < source.length()
            && (Character.isLetterOrDigit(source.charAt(afterName))
                || source.charAt(afterName) == '_')) {
            return -1;
        }
        int newline = source.indexOf('\n', afterName);
        if (newline >= 0) return newline + 1;
        int carriageReturn = source.indexOf('\r', afterName);
        return carriageReturn >= 0 ? carriageReturn + 1 : source.length();
    }
}
