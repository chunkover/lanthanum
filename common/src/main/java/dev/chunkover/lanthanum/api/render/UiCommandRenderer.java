package dev.chunkover.lanthanum.api.render;

import dev.chunkover.lanthanum.core.ui.render.UiRenderCommand;

/**
 * Handles a custom immutable UI render command.
 *
 * <p>This interface is shared by every supported loader. Implementations may
 * use {@link UiRenderContext#platformObject(Class)} for an optional native
 * rendering handle, but should prefer shared context data where possible.</p>
 *
 * @param <C> concrete command type handled by this renderer
 */
@FunctionalInterface
public interface UiCommandRenderer<C extends UiRenderCommand> {
    void render(C command, UiRenderContext context);
}
