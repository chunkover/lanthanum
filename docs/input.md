# Spatial Input and Interaction

## Input abstraction

The core input abstraction is a pointer ray in world space plus source metadata. Sources may include mouse-derived camera rays, controller rays, or other platform-provided pointers. The framework does not assume that every Minecraft platform exposes touch or VR input.

## Surface hit testing

For a flat panel, the ray is transformed into local coordinates and intersected with local Z = 0. The local hit point is converted into UI logical coordinates. Rendering and hit testing must share the same surface transform and dimensions.

For curved or custom surfaces, the surface implementation supplies:
- ray intersection;
- hit point and surface coordinates;
- front/back-face behavior;
- optional normal and depth information.

## Event routing

After hit testing:
1. resolve the topmost eligible target using scene ordering and depth policy;
2. update hover/enter/exit state;
3. dispatch pointer events through capture, target, and bubble phases;
4. apply pointer capture for drag interactions;
5. update focus only according to explicit focus rules;
6. cancel active interactions when the scene closes, target is disposed, or source disconnects.

## Keyboard and text input

Keyboard focus belongs to a scene/component manager. Text input is distinct from key presses to support platform text composition and input methods. The Minecraft adapter is responsible for integrating with the selected version's keyboard/text input lifecycle.

## Multiple pointers

The model should not assume one pointer forever. Pointer IDs and source types are included from the beginning, even if the first implementation only supports one mouse-derived pointer.

## Input safety

A UI event is not proof of permission to perform a gameplay action. The client may request an action, but the server validates permissions, target identity, distance, state preconditions, rate limits, and payload bounds.

## Testing

Input tests use deterministic rays and synthetic pointer events. Required cases include transformed panels, overlapping surfaces, back-face rejection, pointer capture, cancellation, focus transitions, and disposed targets.
