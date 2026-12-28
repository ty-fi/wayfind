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

## Building

Requirements: Android Studio (its bundled JDK works for the command line too) and the Android SDK with platform `android-37.2`.

1. Copy `local.properties.example` to `local.properties` and set `sdk.dir` and `stadia.apiKey` (`STADIA_API` also works; a free key from the [Stadia Maps dashboard](https://client.stadiamaps.com/)). `local.properties` is git-ignored. Instead of the file, you can set the `STADIA_API_KEY` environment variable.
2. From the command line:

   ```sh
   export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
   ./gradlew :core-routing:test      # unit tests, plus the live Stadia smoke test if a key is set
   ./gradlew :app:assembleDebug      # debug APK
   ```

The live test (`StadiaLiveTest`) fetches one real route (about 20 Stadia credits), prints its raw maneuvers, and saves the response to `testdata/routes/`. It is skipped when no key is configured.

Modules so far: `app`, `core-model`, `core-routing`. The rest of the layout in `docs/03-implementation.md` §1.1 (`core-steps`, `core-geo`, `core-data`) is added at the milestone that needs it.
