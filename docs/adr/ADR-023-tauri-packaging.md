# ADR-023: Desktop and Android packaging (Tauri instead of native Android app)

- **Status:** Accepted
- **Date:** 2026-11-27

## Context
The prototype has a native Java Android app (WebView and a location service) and no desktop app, and the final system needs both on top of the same React interface.

## Options
1. Keep the native Android app and build a separate desktop app.
2. Package the same React app with Tauri for desktop and Android.

## Decision
Option 2: package the React app with Tauri for desktop and Android instead of maintaining a native Java Android app, with background location and system notifications on Android (4.1).

## Consequences
- **Good:** One interface for web, desktop and Android.
- **Bad:** Background location on Android with Tauri still has to be proven in the spike 11.3, and the native app stays as the fallback until then.
