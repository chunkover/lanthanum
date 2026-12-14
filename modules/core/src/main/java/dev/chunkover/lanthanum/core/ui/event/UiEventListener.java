package dev.chunkover.lanthanum.core.ui.event;

@FunctionalInterface
public interface UiEventListener {
    void handle(UiEvent event);
}
