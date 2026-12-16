package dev.chunkover.lanthanum.core.render.resource;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ShaderSourcePreprocessorTest {
    @Test
    void placesDefinesAfterVersionDirective() {
        assertEquals("#version 450\n#define QUALITY 2\nvoid main() {}",
            ShaderSourcePreprocessor.injectDefines(
                "#version 450\nvoid main() {}", Map.of("QUALITY", "2")));
    }

    @Test
    void preservesCommentsBeforeVersionDirective() {
        String source = "/* header */\n  // comment\n#version 450\nvoid main() {}";
        assertEquals("/* header */\n  // comment\n#version 450\n#define QUALITY 2\nvoid main() {}",
            ShaderSourcePreprocessor.injectDefines(source, Map.of("QUALITY", "2")));
    }

    @Test
    void injectsDefinesBeforeSourceWhenVersionIsAbsent() {
        assertEquals("#define ENABLED\nvoid main() {}",
            ShaderSourcePreprocessor.injectDefines("void main() {}", Map.of("ENABLED", "")));
    }

    @Test
    void preservesDeterministicCallerOrder() {
        Map<String, String> defines = new LinkedHashMap<>();
        defines.put("SECOND", "2");
        defines.put("FIRST", "1");
        assertEquals("#define SECOND 2\n#define FIRST 1\nsource",
            ShaderSourcePreprocessor.injectDefines("source", defines));
    }

    @Test
    void rejectsMultilineValues() {
        assertThrows(IllegalArgumentException.class,
            () -> ShaderSourcePreprocessor.injectDefines("source", Map.of("BAD", "x\ny")));
    }
}
