# Wayfind: Prototype Screen and Flow Spec

This document describes every screen in the prototype, what is on it, and how it behaves. Implementation details (APIs, algorithms, thresholds) live in `03-implementation.md` and are referenced by section.

## Flow overview

```mermaid
flowchart TD
    A[Home: search destination] --> B{Do activities?}
    B -->|Pin| C[Pin the destination]
    C --> D[Pin feedback]
    D --> E{Trace?}
    B -->|Trace only| F[Trace the route]
    E -->|Yes| F
    E -->|No| H
    F --> G[Trace feedback]
    G --> H[Overview]
    B -->|Skip both| H
    H --> I[Drive]
    I -->|Off route| J[Off-route prompt]
    J -->|I'll find my way| I
    J -->|Take me to Google Maps| K[Google Maps navigation]
    I -->|Arrived| L[How did you do?]
    K -.->|User returns later| L
```

## Screen 1: Home / destination search

**Purpose:** pick where you’re going.

**Contents**
- Search field: “Where to?” Autocomplete results from Stadia geocoding (see `03` §3.3), showing name and address.
- Starting point is the current GPS location. (No custom starting point in the prototype.)
- After a destination is chosen, a short sheet with three choices:
  - **Pin & trace** (default, highlighted)
  - **Trace only**
  - **Skip to overview**
- A small settings entry for: voice on/off, and default activity choice.

**Behavior**
- The route is requested from Stadia as soon as a destination is chosen, in the background, so it is ready for the activities and the overview. The route is **not** shown on any screen until the overview or a feedback screen.
- If routing fails (no network, no route), show a plain message and a button to open Google Maps for the destination instead.

## Screen 2: Pin the destination (optional)

**Purpose:** make the user form a guess about where the destination is relative to where they are.

**Contents**
- A map centered on the user’s location, zoomed so that the true destination is on screen but not centered. (Fit the map to a box around the start and the destination, then expand it 2–3x and jitter the center so the destination isn’t simply “where the box is.”)
- The map uses the **reduced label style** (`03` §3.4): major roads and water/park shapes visible, place and road labels for small roads hidden, and **no label or marker for the destination**.
- Prompt at top: “Where is [destination name]? Tap the map.”
- Tapping places a pin; it can be dragged. A **Check** button confirms.
- **Skip** in the corner.

## Screen 3: Pin feedback

**Contents**
- The user’s pin and the true destination pin, with a dashed line between them.
- A verdict: **Close**, **Roughly**, or **Way off** (rules in `03` §5.1).
- One plain-language sentence in addition to the verdict: “It’s a bit further north than you guessed.” Direction only; no number.
- **Next** button (goes to Trace if chosen, otherwise Overview).

## Screen 4: Trace the route (optional)

**Purpose:** make the user think through which roads they would take.

**Contents**
- Same reduced-label map, now with both the start and the true destination marked.
- Prompt: “Draw the way you’d go. Start at your location.”
- One-finger freehand drawing. Two-finger pan and pinch-zoom remain available so the user can draw a long route across zoom levels. (Drawing is captured as screen points converted to lat/lng as they draw.)
- **Undo** (clears the last stroke) and **Clear**. Multiple strokes are allowed and joined in order.
- **Check** button. **Skip** in the corner.

**Behavior**
- No snapping to roads. The line is exactly what the finger drew.
- If the drawn line doesn’t start near the start or end near the destination, it is still accepted; scoring handles it (`03` §5.2).

## Screen 5: Trace feedback

**Contents**
- The real route (solid, primary color) and the user’s line (semi-transparent, secondary color) overlaid on the same map.
- Verdict: **Close**, **Roughly**, or **Way off**. No numbers shown.
- **Next** goes to the Overview, which then serves as the answer key.

**Out of scope:** per-segment “you went wrong here” callouts. They need road snapping and would be noisy with a finger trace.

## Screen 6: Overview

**Purpose:** give the gist of the route so the drive needs little help. Everyone sees this screen.

**Contents**
- **Map:** the route drawn as 3–5 legs, each in its own distinct color. Each leg labeled once, large, with its road name (“I-95 N”). Everything else on the map is muted: no POIs, minimal labels. Start and destination marked.
- **Summary sentence** above the map, built by rules (`03` §4.4): “Mostly I-95 north, about 40 miles, then right onto US-1 for 6 miles.”
- **Leg list** under the map, matching colors: road name, rough distance, and how you get onto it (“Exit 14 toward Raleigh”).
- Arrival time estimate.
- **Start** button (large). Also a secondary **Open in Google Maps instead**.

**Behavior**
- Tapping a leg in the list highlights it on the map.
- “Start” is the moment the trip is considered started (for the post-trip rating and for timing).

## Screen 7: Drive

**Purpose:** give the minimum guidance while asking the driver to look as little as possible.

**Layout (portrait; landscape the same, side by side)**
- **Current instruction**, very large, bold, high contrast, up to two lines: “Take I-95 North.” Exit numbers and sign text in the instruction where available: “Exit 14 toward Raleigh.”
- Above it, smaller: a **static distance** to the step, measured from the previous step and rounded (“In ¾ mi”, “In 6 mi”; `03` §4.4.1). It is fixed when the instruction appears and **does not update** as the driver moves.
- Under it, smaller: **destination name** and **arrival time**.
- Nothing else. No map, no countdown, no progress bar.
- Dark, high-contrast theme regardless of system setting. Screen kept on.

**Behavior**
- The instruction changes when the driver reaches the point where the previous step ends (`03` §6.2). When it changes:
  - The text crossfades (no flashing).
  - If voice is on, the new instruction is **spoken once** via Android text-to-speech, led by its distance (“In 6 miles, keep left onto I-40 West”).
  - No sound otherwise.
- Instructions are the **simplified steps** (`03` §4), not Valhalla’s raw maneuvers.
- On arrival (within roughly 50 m of the destination, or the final step’s end), the screen shows “You’ve arrived” and moves to the rating screen after a few seconds or on tap.
- Location tracking continues with the screen off, via a foreground service with a persistent notification showing the current instruction.
- A small **End trip** control, deliberately not prominent.

## Screen 8: Off-route prompt

**Trigger:** off-route detection (`03` §6.3).

**Contents**
- The whole drive screen changes state clearly: a strong color change (for example, amber background) and the text “Off route.”
- Spoken once: “You’re off route.”
- Two very large buttons, each taking roughly half the screen:
  - **I’ll find my way**
  - **Take me to Google Maps**

**Behavior**
- **I’ll find my way:** request a new route from the current position (`03` §6.4), simplify it, and return to the Drive screen with the new first instruction, spoken once. No new overview.
- **Take me to Google Maps:** launch Google Maps turn-by-turn navigation to the destination (`03` §3.5). Wayfind stops tracking. The trip is marked as “handed off.”
- If neither button is tapped and the driver gets back onto the route on their own, the prompt dismisses itself and the drive continues. If they stay off route and don’t tap, Wayfind automatically does the same as “I’ll find my way” after about 20 seconds, so that the screen is never stuck showing a stale instruction.
- Repeated off-route events within a short window don’t re-announce; see `03` §6.3.

## Screen 9: How did you do?

**Contents**
- “How did you do?” and three large choices: **Easy**, **Some trouble**, **Got lost**.
- Shown on arrival, or the next time the app is opened after a handoff to Google Maps (then also asking “Did you make it?”).

**Behavior**
- Stored locally with the trip record (`03` §7). No further analysis in the prototype.

## Global rules

- **Nothing interactive is required while moving** except the off-route choice, and that has an automatic fallback.
- **No LLM-generated text anywhere.** All text comes from templates plus route data.
- **Units:** miles and feet for US locale, km and m otherwise. Distances appear on the Overview, Pin feedback, and as the static per-step distance on the Drive screen (no live distances).
