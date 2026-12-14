# Vision, Goals, and Non-Goals

## One-sentence vision

Lanthanum is a reusable spatial-interface framework that lets Minecraft mod developers author, render, and interact with custom 2D and 3D interfaces in the game world.

## The problem

Minecraft already has a conventional GUI model: screens and HUD layers are primarily 2D surfaces associated with the player's display. A mod can draw a screen onto a texture and place that texture on a world-space plane, but this is only a rendering technique. By itself it does not provide a coherent developer experience for:

- defining reusable interface components;
- placing and transforming panels in 3D space;
- mapping pointer rays back to local UI coordinates;
- routing pointer, keyboard, scroll, drag, and focus events;
- supporting both ordinary 2D controls and genuinely 3D controls;
- managing several panels, lifetimes, animation, and interaction policies;
- integrating with Minecraft's evolving rendering lifecycle;
- separating visual client behavior from authoritative server actions.

Lanthanum aims to provide those shared foundations.

## Goals

1. **Public modder API.** Another mod should be able to declare a spatial UI, attach it to a world position or entity, provide content, and receive typed interaction events.
2. **Customizability.** Developers can create custom components, layouts, renderers, geometry, materials, and input behavior. Built-in widgets must not define the limits of the framework.
3. **Two complementary visual models.**
   - Surface UI: conventional 2D layouts rendered onto flat, curved, or otherwise parameterized surfaces.
   - Native spatial UI: 3D geometry and controls with actual depth and spatial transforms.
4. **World integration.** Panels can be fixed in the world, attached to entities, or follow a camera/player according to an explicit placement policy.
5. **Consistent interaction.** Rendering and hit testing use the same geometry and transform definitions.
6. **Performance awareness.** Support visibility checks, bounded update work, batching opportunities, and explicit quality settings.
7. **Platform isolation.** Keep the public API independent of loader-specific types wherever practical.
8. **Safe game integration.** Client input does not bypass server authority.

## Non-goals

- Replacing every vanilla Minecraft screen.
- Automatically converting every existing Screen into a perfect spatial interface.
- Providing a complete general-purpose game engine or 3D editor.
- Requiring all interfaces to use a single visual style or widget set.
- Guaranteeing compatibility with every rendering, shader, optimization, or VR mod.
- Running arbitrary mod code on a server merely because a client displayed a panel.
- Promising literal support for every possible UI. The framework exposes escape hatches; each renderer and platform still has technical limits.

## Target experience

A mod developer should eventually be able to:

1. construct a SpatialScene;
2. add a panel or custom spatial component;
3. choose a placement mode and transform;
4. provide a component tree or custom renderer;
5. register interaction callbacks;
6. open, close, update, and dispose the scene through a stable lifecycle API;
7. optionally synchronize a constrained view model with the server.

A consumer should see a coherent interface in the world and interact with it using the available input method, without needing to understand render targets, camera matrices, or loader event differences.

## Product distinction

A screen-projection mod primarily makes an existing screen visible in 3D. Lanthanum's central product is the authoring and runtime framework: it gives third-party mods an API to create interfaces whose structure, appearance, placement, and interaction are designed for spatial presentation. Screen projection may later be offered as an optional compatibility adapter, not as the definition of the project.

## Success criteria

- A third-party mod can build a useful custom panel without depending on Lanthanum internals.
- A panel's rendered surface and hit-test surface agree under translation, rotation, and scale.
- Core geometry and scene behavior can be tested without launching Minecraft.
- The first supported Minecraft/loader combination has a tested rendering and input adapter.
- Unsupported platform behavior fails predictably and is documented.
