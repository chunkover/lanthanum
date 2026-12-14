# ADR-0002: Support surface and native spatial rendering

- Status: Accepted
- Date: 2026-12-14

## Context

A texture-mapped panel is efficient and well suited to conventional controls, but it cannot represent every spatial interaction. Native geometry supports depth-aware controls but makes text and complex layouts more expensive to build.

## Decision

Design two complementary rendering models:
1. Surface UI with logical 2D coordinates mapped to a 3D surface.
2. Native spatial UI with 3D geometry and interaction volumes.

They may coexist in one scene. Neither is allowed to become the only public extension path.

## Consequences

- The render API needs a common scene/transform model and distinct render contributions.
- Input must support both surface mapping and native spatial hit geometry.
- The first vertical slice will implement surface UI first; native spatial rendering follows.
