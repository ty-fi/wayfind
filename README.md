# Wayfind

*Formerly “Bearings.” Renamed December 2026 because “wayfind” is a verb: the app is about the user doing the finding.*

Wayfind is a navigation app that builds the user’s sense of direction instead of replacing it. Conventional turn-by-turn navigation gets people to the destination while removing all of the spatial reasoning that would teach them the area. Wayfind asks the user to do some of that reasoning before the trip, then gives sparse, road-level guidance during the trip, and steps in only when they go off route.

## Documents

| File | What it covers |
|---|---|
| `README.md` | This file, the one-paragraph pitch, and the history of the idea |
| [`01-concept.md`](docs/01-concept.md) | The problem, the principles, and what the prototype is (and is not) |
| [`02-prototype-spec.md`](docs/02-prototype-spec.md) | Every screen and flow in the prototype, with exact contents and behavior |
| [`03-implementation.md`](docs/03-implementation.md) | Stack, Stadia setup, the step-simplification rules, trace scoring, off-route detection, data model, and the test corpus |
| [`04-decisions-and-open-questions.md`](docs/04-decisions-and-open-questions.md) | What has been decided and why, plus what is still open |

Read them in order. A developer (or Claude Code) should be able to build the prototype from `02` and `03` alone.

## Where this came from

- **Early November 2026, text chat** “Navigation apps that build geographic intuition.” Produced the *Bearings Design Spec v0.2* (two phases: Plan and Go, with an extensive driving-safety framework) and a *Phase 1 Software Development Plan* (web-first PWA, React, MapLibre, FastAPI, self-hosted Valhalla on the homelab).
- **December 2026, voice call while driving.** Narrowed the idea to a minimal Android prototype, moved routing off the homelab onto Stadia Maps, brought a very sparse version of live guidance into the prototype, and renamed the project Wayfind. These documents capture that call and supersede the earlier dev plan where they disagree.

## One-line summary of the prototype

A native Android app (Kotlin) on OpenStreetMap data via Stadia Maps: optionally guess where the destination is and trace the route with your finger, see a simple colored overview of the route, then drive with one big text instruction at a time, spoken once, plus a quiet off-route alert that offers “I’ll find my way” or “Take me to Google Maps.” A single “How did you do?” at the end.
