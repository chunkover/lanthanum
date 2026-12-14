# ADR-0003: Isolate Minecraft renderer lifecycle

- Status: Accepted
- Date: 2026-12-14

## Context

Minecraft rendering APIs and lifecycle phases change across releases and loaders. Recent renderer designs separate extraction/state preparation from GPU submission. Direct OpenGL assumptions are not a safe shared contract.

## Decision

Keep render descriptions backend-neutral and immutable. Implement per-version/per-loader adapters that translate those descriptions into supported Minecraft render-state and submission APIs. No GPU object or raw GL call enters core/UI public APIs.

## Consequences

- A target Minecraft release must be selected before the first real renderer adapter.
- Render extraction and submission phases remain explicit.
- Optional effects can expose capability flags and fallbacks.
