package dev.chunkover.lanthanum.core.render.resource;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ShaderDescriptorTest {
    @Test
    void storesImmutableShaderMetadata() {
        var shader = new ShaderDescriptor(
            RenderResourceId.parse("example:ui_vertex"),
            RenderResourceId.parse("example:shaders/ui.vert"),
            ShaderDescriptor.Stage.VERTEX,
            "main",
            Map.of("USE_FOG", "0")
        );
        assertEquals(ShaderDescriptor.Stage.VERTEX, shader.stage());
        assertEquals("main", shader.entryPoint());
        assertEquals("0", shader.defines().get("USE_FOG"));
        assertThrows(UnsupportedOperationException.class,
            () -> shader.defines().put("OTHER", "1"));
    }

    @Test
    void exposesDefinesInDeterministicSortedOrder() {
        var defines = new java.util.LinkedHashMap<String, String>();
        defines.put("Z_LAST", "2");
        defines.put("A_FIRST", "1");
        defines.put("M_MIDDLE", "3");

        var shader = new ShaderDescriptor(
            RenderResourceId.parse("example:ordered"),
            RenderResourceId.parse("example:shaders/ordered.vert"),
            ShaderDescriptor.Stage.VERTEX,
            "main",
            defines
        );

        assertEquals(java.util.List.of("A_FIRST", "M_MIDDLE", "Z_LAST"),
            java.util.List.copyOf(shader.defines().keySet()));
    }

    @Test
    void rejectsInvalidEntryPointAndDefineNames() {
        var id = RenderResourceId.parse("example:shader");
        var source = RenderResourceId.parse("example:shader_source");
        assertThrows(IllegalArgumentException.class, () -> new ShaderDescriptor(
            id, source, ShaderDescriptor.Stage.VERTEX, "not valid", Map.of()));
        assertThrows(IllegalArgumentException.class, () -> new ShaderDescriptor(
            id, source, ShaderDescriptor.Stage.VERTEX, "main", Map.of("bad name", "1")));
    }
}
