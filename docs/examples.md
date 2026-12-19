# Loader Examples and In-Game Verification

The Fabric and NeoForge examples are executable integration fixtures for Lanthanum. They are not showcase-only mods and must exercise the same backend-neutral scenario through each loader.

## Goals

- Verify the complete path from mod initialization to runtime scene extraction, loader render submission, pointer routing, keyboard focus, text input, and resource teardown.
- Exercise only public Lanthanum APIs from the example scenario. Loader-specific entrypoints may use their platform's public initialization and lifecycle APIs.
- Keep the common scenario and its expected behavior identical across Fabric and NeoForge.
- Make regressions reproducible with a documented manual checklist and machine-readable scenario assertions where possible.
- Do not treat successful compilation or CI as proof of correct in-game rendering or input.

## Intended project layout

```text
examples/
  common/src/main/java/  # Shared source directory compiled into both loader examples
  fabric/                # Fabric client entrypoint and development run configuration
  neoforge/              # NeoForge client entrypoint and development run configuration
```

The Fabric and NeoForge examples are separate artifacts and are not bundled into either production Lanthanum loader artifact. The common directory is a shared source directory, not a separate Gradle subproject; each example compiles the same scenario sources against its own loader. Loader-specific entrypoints only bootstrap the scenario and own loader lifecycle integration.

## Current scenario

The shared scenario creates a camera-relative spatial instance with a flat UI surface, background, title, clickable counter, secondary focus target, a text-input target, a scroll target, a drag diagnostics target, and a UI-root replacement control. The text target opts into text input and displays committed text separately from active IME pre-edit text. Composition cancellation clears only the pre-edit display; committed text remains intact. The scroll target displays a bounded counter updated by wheel input. The focus target also emits a small custom triangle mesh through `CustomGeometryCommand`, alongside its built-in background and text. The drag target displays separate `DRAG_START`, `DRAG_MOVE`, `DRAG_END`, and `POINTER_CANCEL` counts. Pressing the replacement control swaps the surface to a second UI root during `POINTER_DOWN`; the replacement screen reports the cancellation count and provides a restore control.

This exercises the public focus and text event path at the common scenario boundary. It is still a smoke fixture: successful compilation does not prove actual keyboard, text, or IME delivery in a running client.

The scenario is intended to grow further to include:

- Additional custom shapes and materials beyond the initial triangle.
- Resource replacement and lifecycle stress cases.

The scenario must be usable in a normal world without requiring commands, external assets, or a resource pack.

## Shared behavior contract

| Area | Required observable result |
| --- | --- |
| Bootstrap | The example initializes once and registers its scenario without crashing. |
| Placement | The surface follows the configured camera-relative placement and disappears when its placement is unavailable. |
| Rendering | Surface, background, text, and the custom triangle mesh render consistently; depth and transparency are verified separately. |
| Pointer | Hover, press, release, click, drag, cancellation, and scroll reach the expected target. The drag target reports lifecycle event counts; the scroll counter changes only when the wheel is used over its scroll target. |
| Focus | Pointer press focuses eligible controls; Tab and Shift+Tab move focus deterministically. |
| Text | Committed text reaches the focused text control exactly once. |
| IME | Composition update, commit, and cancellation preserve the correct owner and caret/selection metadata. |
| Replacement | Pressing the replacement control swaps the UI root during an active press, produces `POINTER_CANCEL` on the old target, and does not leak the old press into the replacement root. The replacement screen can restore the original UI. |
| World lifecycle | Leaving and re-entering a world does not retain stale scene, focus, or pointer state. |
| Shutdown | Client shutdown retires resources without blocking indefinitely or leaking callbacks into a later session. |

## Development commands

The intended entrypoints are:

- Fabric: `gradle :examples:fabric:runClient`
- NeoForge: `gradle :examples:neoforge:runClient`

Both loader projects and their Loom platform settings are now part of the Gradle build. CI validates that the client run task graphs can be configured with `--dry-run`; this does not launch Minecraft and is not evidence of in-game behavior.

## Verification layers

1. **Compilation:** build both example artifacts against the same repository revision.
2. **Automated integration checks:** test common scenario construction and lifecycle contracts without a live renderer; test loader bootstrap and metadata through each loader's development environment.
3. **In-game verification:** launch each loader, enter a world, and execute the manual matrix below.
4. **Regression record:** record Minecraft version, loader and API versions, Java version, OS, GPU/driver, scenario revision, observed results, and logs for any failure.

## Manual in-game matrix

Run the same sequence independently on Fabric and NeoForge:

1. Launch a clean client and confirm there are no mixin, event-registration, or resource initialization errors.
2. Enter a world and confirm the spatial surface appears in the intended position and orientation.
3. Move the pointer across the surface and verify hover transitions.
4. Click the button repeatedly; verify exactly one increment per completed click.
5. Press and hold on the drag target, move beyond the drag threshold, then release; verify `DRAG_START`, repeated `DRAG_MOVE`, and one `DRAG_END`, with no click. Repeat by pressing the `Replace UI root` control; verify the replacement screen appears, the old control's cancellation count is reflected on the new screen, and no click or `DRAG_END` follows the cancelled press. Use `Restore original UI` to return.
6. Scroll over the scroll target and outside the surface; verify the visible counter changes only for the target and only the UI consumes the former.
7. Focus each eligible control by pointer and keyboard; verify Tab and Shift+Tab traversal.
8. Focus the text target, type Latin text, and use an IME composition/commit/cancel sequence. Verify committed text appears once, pre-edit text is temporary, and cancellation preserves prior committed text.
9. Press the `Replace UI root` control and verify the UI swaps during `POINTER_DOWN`, the old target receives `POINTER_CANCEL`, and the replacement root receives no stale release/click. Restore the original UI and repeat.
10. Leave and re-enter the world; verify no stale input, focus, or scene state.
11. Close the client; verify orderly teardown and inspect logs for exceptions.

## Acceptance criteria

An example is not considered verified merely because it builds or displays a surface. Every shared behavior above must be exercised in-game on both loaders. Any unsupported behavior must be recorded explicitly rather than silently skipped. Loader parity is a release gate: a feature that works only on one loader remains incomplete.

The examples are development fixtures. They do not imply API stability, a public release, or a release/tag milestone.
