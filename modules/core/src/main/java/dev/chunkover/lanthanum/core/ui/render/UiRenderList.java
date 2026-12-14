package dev.chunkover.lanthanum.core.ui.render;

import java.util.List;

/** Immutable ordered render data for one UI extraction pass. */
public record UiRenderList(List<UiRenderCommand> commands) {
    public UiRenderList {
        commands = List.copyOf(commands);
    }

    public int size() {
        return commands.size();
    }

    public boolean isEmpty() {
        return commands.isEmpty();
    }
}
