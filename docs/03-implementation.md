# Wayfind: Implementation Spec

Companion to `02-prototype-spec.md`. This is the level of detail needed to build the prototype without re-deriving any decisions. Library versions and API details should be checked against current docs at build time; anything marked **verify** is from memory or a secondary source.

---

## 1. Platform and stack

| Layer | Choice | Notes |
|---|---|---|
| Language | Kotlin | Native Android. Chosen over Flutter because the prototype is single-developer and Android-only. A later iOS version is mostly a UI rewrite; keep core logic in plain Kotlin modules so it can move to Kotlin Multiplatform. |
| UI | Jetpack Compose (Material 3) | Google’s standard UI toolkit. |
| Map | MapLibre Native for Android | Open-source map renderer; loads a Stadia style URL. Use the Compose wrapper if a maintained one exists at build time, otherwise wrap `MapView` in `AndroidView`. |
| Routing | Stadia Maps routing API (hosted Valhalla) | No server of our own. |
| Geocoding | Stadia Maps geocoding (autocomplete + search) | |
| Map tiles / style | Stadia Maps vector tiles and a style JSON, modified at runtime | See §3.4. |
| HTTP | OkHttp + Retrofit, or Ktor client | Either is fine; pick one. |
| JSON | kotlinx.serialization | |
| Geometry | JTS Topology Suite | Distances, line resampling, projections done by hand (§5.0). |
| Location | Fused Location Provider (Google Play services) | Falls back to `LocationManager` if Play services are missing. |
| Background tracking | Foreground service, type `location` | Keeps tracking with the screen off. |
| Voice | Android `TextToSpeech` | Built in. |
| Storage | Room (trip records) + DataStore (settings) | |
| Concurrency | Kotlin coroutines + Flow | |
| Tests | JUnit 5 for core modules; golden-file tests for the step simplifier | |

### 1.1 Module layout

```
wayfind/
  app/                 Compose screens, navigation, DI, Android services
  core-model/          Plain data classes: Route, Maneuver, SimpleStep, Leg, LatLng
  core-routing/        Stadia API client, Valhalla JSON parsing, polyline decoding
  core-steps/          Step simplifier + instruction templates (pure Kotlin, no Android)
  core-geo/            Projection, resampling, trace/pin scoring, route progress, off-route (pure Kotlin + JTS)
  core-data/           Room database, DataStore
  testdata/            Recorded Valhalla responses (the corpus) and recorded GPS traces
```

`core-steps` and `core-geo` must have **no Android dependencies**, so they are fast to unit test and portable to Kotlin Multiplatform later.

### 1.2 Android permissions

- `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`
- `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`
- `POST_NOTIFICATIONS` (Android 13+, for the foreground service notification)
- `INTERNET`
- `WAKE_LOCK` is not needed if the drive screen uses `keepScreenOn`.

Background location permission (`ACCESS_BACKGROUND_LOCATION`) is not needed, because tracking runs in a foreground service started while the app is visible.

---

## 2. Data flow

```mermaid
flowchart LR
    S[Search box] -->|autocomplete| G[Stadia geocoding]
    G --> D[Destination]
    D -->|start + destination| R[Stadia route API]
    R --> P[Parse Valhalla JSON]
    P --> SS[Step simplifier]
    P --> LG[Leg builder]
    SS --> DRV[Drive screen]
    LG --> OV[Overview screen]
    P --> SC[Pin / trace scoring]
    GPS[Location service] --> PR[Route progress + off-route]
    PR --> DRV
    PR -->|off route + find my way| R
    PR -->|off route + bail| GM[Google Maps intent]
```

---

## 3. External services

### 3.1 Stadia Maps account and cost

- Free plan: **200,000 credits per month, no credit card, non-commercial use only**. Covers tiles, geocoding and routing from one pool.
- Credit costs (**verify**; from a third-party comparison): roughly **20 credits per route or geocode, 1 per map tile**.
- Expected use per trip: ~20 geocoding/autocomplete calls worst case (debounce, see below), 1 route, 0–3 reroutes, a few hundred tiles. Call it under 1,000 credits per trip even with heavy panning. Two dozen trips a month is well under 25,000.
- The free plan is non-commercial. If Wayfind ever charges money or is used by a company, move to a paid plan.

**API key handling.** Android apps can’t use Stadia’s domain-based auth, so use an API key. Keep it out of the repository: put it in `local.properties`, read it into `BuildConfig` at build time. Accept that a key in an APK can be extracted; for a prototype that’s fine. Watch usage in the Stadia dashboard.

### 3.2 Routing request

Stadia’s routing endpoint accepts Valhalla-format JSON (**verify the exact URL and parameters in Stadia’s docs**). Request shape:

```json
{
  "locations": [
    { "lat": 35.7796, "lon": -78.6382, "heading": 90, "heading_tolerance": 45 },
    { "lat": 35.9940, "lon": -78.8986 }
  ],
  "costing": "auto",
  "units": "miles",
  "directions_options": { "language": "en-US" },
  "id": "trip-uuid"
}
```

- `heading` on the first location only when rerouting while moving (§6.4), so the new route doesn’t begin with a U-turn.
- Use `units` from locale.

Response fields we use (**verify names against Valhalla docs**):

- `trip.legs[0].shape`: encoded polyline, **precision 6** (not 5, which is Google’s).
- `trip.legs[0].maneuvers[]`, each with:
  - `type` (integer maneuver type, see §4.1)
  - `instruction` (Valhalla’s own text; used only as a fallback)
  - `street_names`, `begin_street_names`
  - `length` (in requested units), `time` (seconds)
  - `begin_shape_index`, `end_shape_index` (indices into the decoded shape)
  - `sign` (optional): `exit_number_elements`, `exit_branch_elements`, `exit_toward_elements`, `exit_name_elements`, each an array of `{ "text": ... }`
  - `roundabout_exit_count` (for roundabouts)
- `trip.summary.length`, `trip.summary.time`

Save every raw response a developer sees during testing to `testdata/` (§8).

### 3.3 Geocoding

- Autocomplete as the user types, **debounced 300 ms, minimum 3 characters**, with the user’s location as a focus point so nearby results rank first.
- A full search on submit if autocomplete gave nothing.
- Store the chosen result’s name, address label, and coordinates.

### 3.4 Map style and the reduced-label map

- Start from one Stadia style (a light, low-detail one suits the activities).
- At runtime, fetch the style JSON, then modify it before handing it to MapLibre:
  - **Activity style (pin, trace):** remove symbol layers for POIs, house numbers, and minor road labels. Keep motorway/trunk/primary road labels and water/park fills. Keep place names only at city level. Never show the destination’s own label (it is usually a POI or address, so removing POI labels covers it).
  - **Overview style:** same as activity style, then add the route legs as line layers and leg labels as symbol layers (§4.4).
- Identify layers by `source-layer` and `type: symbol` rather than by layer id, so the filter survives style updates. Log which layers were removed so it can be tuned.

### 3.5 Google Maps handoff

Launch turn-by-turn navigation in Google Maps:

```kotlin
val uri = Uri.parse("google.navigation:q=${dest.lat},${dest.lng}&mode=d")
val intent = Intent(Intent.ACTION_VIEW, uri).setPackage("com.google.android.apps.maps")
```

If Google Maps isn’t installed, fall back to the cross-platform Maps URL with `api=1`, `destination=lat,lng`, and `dir_action=navigate` (opens in a browser or any app that claims it). Google Maps computes its own route from the current position; Wayfind’s route can’t be passed over, which is fine mid-trip.

---

## 4. Step simplification

This is the most important logic in the app and the part most worth testing. It converts Valhalla’s detailed maneuvers into the few instructions shown while driving. **No LLM**: rules plus templates only.

### 4.1 Maneuver types (Valhalla, **verify numbers**)

| Group | Types |
|---|---|
| Start | 1 start, 2 start right, 3 start left |
| Destination | 4 destination, 5 destination right, 6 destination left |
| Name change | 7 becomes |
| Continue | 8 continue |
| Turns | 9 slight right, 10 right, 11 sharp right, 14 sharp left, 15 left, 16 slight left |
| U-turns | 12 U-turn right, 13 U-turn left |
| Ramps | 17 ramp straight, 18 ramp right, 19 ramp left |
| Exits | 20 exit right, 21 exit left |
| Forks | 22 stay straight, 23 stay right, 24 stay left |
| Merge | 25 merge |
| Roundabout | 26 enter roundabout, 27 exit roundabout |
| Ferry | 28 enter ferry, 29 exit ferry |

Implement as a Kotlin `enum` with an `UNKNOWN` fallback so new types don’t crash parsing.

### 4.2 Road naming

A helper used everywhere (`RoadNames` and `displayRoad` in `core-steps`):

1. Use the **first name Valhalla gives**, not a ranking by road class (decided 2026-12-27). Valhalla already lists route numbers first on highways (`["I 885 North", "Durham Freeway"]`) and street names first on surface streets (`["South Roxboro Street", "US 15 Business"]`), which matches what the signs say. Ranking by class would turn Roxboro Street into “US-15 Business.”
   - **Turns:** use `begin_street_names` when present. It names the road at the turn, which is the street sign the driver sees (“Turn right onto North McDowell Street” rather than “onto US 70”).
   - **Exits and forks:** prefer the sign’s first `exit_branch_elements` entry. It is what the sign says, and it can differ from `street_names` (an exit signed “Wade Avenue” whose `street_names` are `["US 70", "NC 50"]`).
   - If the chosen name is a route number without a direction and the sign or another name gives the same route with one, use that (`NC 147` + sign `NC 147 North` → “NC-147 North”).
2. Otherwise, if the maneuver has sign text, use that.
3. Otherwise the step is **unnamed**: the road is left out (“Turn left”, not “Turn left onto the road”) and the step is flagged so tests can count them.

Route numbers are normalized: `I 40 W` → “I-40 West”, `US 15 Business` → “US-15 Business”, `NC 147` → “NC-147”. Valhalla separates them with spaces, not hyphens.

Two road names are **the same road** if any of their normalized names match, ignoring a trailing direction on route numbers (Valhalla often lists both a name and a number, e.g. `["Capital Boulevard", "US 1"]`). This check uses every name, not just the displayed one.

### 4.3 Rules, applied in order

Each rule works on a list of steps and returns a new list. Keep each rule a separate function so it can be tested alone.

1. **Parse.** One raw step per maneuver, carrying type, road names, sign info, length, time, and shape index range.
2. **Drop continues.** Remove `continue` (8) and `stay straight` (22) when the road stays the same. Add their length to the previous step.
3. **Drop same-road forks.** Remove `stay left/right` (23, 24) when the road name is the same before and after. Keep them when the road changes (a highway split: “Keep left onto I-40 West”). Also keep them, even on a shared name, when the fork’s sign has an exit number or a branch to a different road: I-885 North and NC-147 both carry “Durham Freeway,” but the split between them is a real choice.
4. **Keep name changes, reworded.** `becomes` (7) is kept as “Road becomes [name]” only when the new name is a different road (§4.2). Drop it when only the formatting differs.
5. **Collapse highway exits.** A ramp or exit (17–21), optionally followed by a fork (22–24) and/or a merge (25, and merge right/left 37/38), becomes **one** step: “Take exit [number] toward [toward text] onto [road].” Omit parts that are missing (“Take the exit toward …” when there is no number). The merge’s road is the destination road, else the sign’s branch. A fork or merge is only absorbed while the part before it is shorter than **1.5 km** (`RAMP_MAX_METERS`): Valhalla sometimes labels a maneuver “exit” and then runs it for miles before the next fork, and those must stay separate steps. A “toward” that names the destination road itself is skipped in favor of the next one.
6. **Collapse roundabouts.** Enter (26) + exit (27) becomes “At the roundabout, take the [ordinal] exit onto [road].”
7. **Merge jogs.** Two consecutive turns where the first step is shorter than **150 m (500 ft)** become one: “Right onto Oak Street, then a quick left onto Elm Street.” At most two turns per merged step; a third starts a new step.
8. **Start step.** “Head [compass direction] on [road].” Compass direction, 8-way, from the bearing to the first shape point at least 30 m along the start maneuver, but never past the start maneuver’s end (the first segment can be a few feet long, and looking further reads the next turn instead).
9. **Destination step.** “[Destination name] is on your [left/right]” (or just “Arrive at [name]”).
10. **Final check.** No two consecutive steps on the same road with no action between them; if found, merge them. Count `unnamed` steps.

### 4.4 Instruction templates

| Step kind | Template | Example |
|---|---|---|
| Start | Head {dir} on {road} | Head north on Glenwood Avenue |
| Turn | Turn {left/right} onto {road} | Turn right onto Wade Avenue |
| Slight turn | Bear {left/right} onto {road} | Bear left onto Oberlin Road |
| Sharp turn | Sharp {left/right} onto {road} | Sharp right onto Hillsborough St |
| U-turn | Make a U-turn onto {road} | |
| Highway entry | Take {road} | Take I-440 West |
| Exit | Take exit {n} toward {toward} onto {road} | Take exit 14 toward Raleigh onto US-1 |
| Fork (road changes) | Keep {left/right} [at exit {n}] onto {road} | Keep left at exit 9 onto NC-147 North |
| Continue (road changes) | Continue onto {road} | Continue onto Oak Street |
| Merge (not after a ramp) | Merge onto {road} | |
| Name change | Road becomes {new} | Road becomes US-1 |
| Roundabout | At the roundabout, take the {nth} exit onto {road} | |
| Jog | {Turn A}, then a quick {left/right} onto {road B} | Right onto Oak St, then a quick left onto Elm St |
| Ferry | Take the ferry to {name} | |
| Destination | {dest} is on your {side} | Whole Foods is on your right |

Instruction text itself never includes distances or times; the distance is a separate label (§4.4.1).

#### 4.4.1 Static step distance

Each drive-screen instruction except the first carries a distance: the previous step’s `lengthMeters` (the distance from that step to this one). It is computed once and **never updated** from GPS, so it reads the same the whole time the instruction is shown. (`DriveDistance` in `:core-steps`.)

- Under 2 mi: round to the nearest ¼ mi (“In ¼ mi”, “In 1½ mi”).
- 2 mi and up: round to the nearest mile (“In 6 mi”).
- If it rounds to zero (under ⅛ mi), show nothing.
- Spoken once with the instruction: “In 6 miles, keep left onto I-40 West”; “In a quarter mile, turn right onto …”.
- Kilometers use the same rule for now (¼ km steps under 2 km, then whole km); revisit for metric users.

Unnamed roads drop the `onto {road}` part. Unknown maneuver types fall back to Valhalla’s own instruction text.

**Highway entry vs turn:** a ramp (17–19) with no exit number becomes “Take {road}.” A plain turn always stays “Turn {left/right} onto {road},” even onto an Interstate or US route: US routes are often ordinary streets, and dropping left/right would lose the one thing the driver needs at an intersection. (The original spec used “Take” for turns onto Interstate/US roads too; changed during M1.)

### 4.5 Worked example (illustrative)

Raw Valhalla maneuvers (simplified):

1. start · Glenwood Ave · 0.3 mi
2. continue · Glenwood Ave · 0.8 mi
3. right · Wade Ave · 1.1 mi
4. ramp right · toward I-440 W · 0.2 mi
5. merge · I-440 W · 3.0 mi
6. stay left · I-440 W (I-40 W) · 0.4 mi
7. exit right · sign: 293, toward Durham · 0.3 mi
8. merge · I-40 W · 18 mi
9. exit right · sign: 279B, toward Durham Freeway · 0.4 mi
10. merge · NC-147 N · 6 mi
11. destination

Simplified:

1. Head north on Glenwood Avenue
2. Turn right onto Wade Avenue
3. Take I-440 West *(rules 5: ramp + merge)*
4. Take exit 293 toward Durham onto I-40 West *(rules 3 & 5: same-road fork dropped, exit + merge collapsed)*
5. Take exit 279B toward Durham Freeway onto NC-147 North
6. [Destination] is on your right

Eleven raw maneuvers become six instructions. (Exit numbers here are illustrative, not checked.)

### 4.6 Building the overview legs

1. Walk the simplified steps. Each step after the start defines a **segment**: the road it puts you on and the distance until the next step.
2. Join consecutive segments on the same road (§4.2).
3. Mark a segment **major** if it is at least `max(10% of total length, 0.5 mi / 0.8 km)`.
4. Merge each non-major segment into its neighbor (prefer the following major segment, else the previous). Its distance is added; its road name is dropped.
5. If more than **5** legs remain, raise the threshold and repeat.
6. Each leg gets: road name, distance, entry instruction (the step that started it, e.g. “Exit 293 toward Durham”), and the shape index range for drawing.

Colors: a fixed 5-color palette that is distinguishable for common color blindness (e.g. from the Okabe–Ito set), assigned in order.

Summary sentence:
- If one leg is **≥ 60%** of the distance: “Mostly {road}, about {d}.” then for other legs in order “Then {turn word} onto {road}.”
- Otherwise: “{road1} for {d1}, then {road2} for {d2}, then {road3}.”
- Round distances: under 1 mi to the nearest 0.1; 1–10 mi to the nearest whole; over 10 to the nearest 5.

---

## 5. Pin and trace scoring

### 5.0 Projection

All geometry in meters on a **local flat projection** centered on the route’s midpoint:

```
x = R · cos(lat0) · (lon − lon0) · π/180
y = R · (lat − lat0) · π/180     (R = 6,371,000 m)
```

Accurate enough for trips up to a few hundred km. Convert once, then use JTS `LineString` / `Point` in that plane.

### 5.1 Pin verdict

- `error` = distance from the user’s pin to the true destination.
- `scale` = straight-line distance from start to destination.
- `ratio = error / scale`.
- **Close** if `ratio < 0.15` or `error < 300 m`; **Roughly** if `ratio < 0.35`; else **Way off**.
- Direction sentence: bearing from the pin to the true destination, mapped to 8 compass words: “It’s a bit further north-east than you guessed.” Use “a bit” for Close and Roughly, nothing for Way off.

### 5.2 Trace verdict (symmetric mean distance)

The idea is “the area between the two lines, divided by the route length,” i.e. how far off you were on average. Computing a true area is fiddly when a finger line crosses the route, so use the symmetric mean distance, which measures the same thing and is robust:

1. Resample the route and the trace to evenly spaced points, spacing `= route length / 200` (min 10 m).
2. `a` = mean distance from each **trace** point to the **route** line.
3. `b` = mean distance from each **route** point to the **trace** line.
4. `d = (a + b) / 2`.
5. `ratio = d / route length`.

`b` punishes a trace that covers only part of the route; `a` punishes wandering off. Neither needs road snapping.

Starting thresholds (tune with real traces):
- **Close** if `ratio < 0.03` or `d < 200 m`
- **Roughly** if `ratio < 0.08`
- **Way off** otherwise

Log `d`, `ratio`, and the verdict for every trace during testing so the thresholds can be tuned on real data.

---

## 6. Live guidance

### 6.1 Location service

- Foreground service, started when the user taps **Start**.
- Request high-accuracy updates every **1 s**.
- Publishes a `StateFlow<DriveState>` that the Drive screen observes.
- Notification shows the current instruction and an **End trip** action.

### 6.2 Route progress and step advancement

Maintain `progressIndex`: the position along the route shape, as a fractional shape index.

On each GPS fix:
1. Ignore fixes with horizontal accuracy worse than **50 m**.
2. Search for the closest point on the route **only within a window** from `progressIndex − 50 m` to `progressIndex + 2 km` along the route. This prevents snapping to a different part of the route that passes nearby (e.g. a return leg on a parallel road).
3. If the closest distance is within the on-route tolerance (§6.3), update `progressIndex` (never moving backward by more than 50 m).

The **displayed instruction** is the next simplified step whose begin point is ahead of `progressIndex`. It advances when `progressIndex` passes that step’s begin shape index **plus 30 m** (so the driver is clearly through the maneuver before the next instruction appears). When it advances, speak it once.

This means while driving 40 miles on I-95, the screen reads “In 40 mi · Take exit 293 toward Durham onto I-40 West” the whole way. That is intentional: the distance sets expectations when the step appears, and after that the driver watches for the sign, not a countdown.

### 6.3 Off-route detection

- `offDistance` = distance from the fix to the route within the search window.
- `tolerance = max(100 m, 2 × fix accuracy)`.
- **Off route** when `offDistance > tolerance` continuously for **10 s** and speed > **2 m/s** (so standing in a parking lot doesn’t trigger it).
- **Back on route** when `offDistance < tolerance` for **5 s**.
- After an off-route announcement, don’t announce again for **60 s**.
- Show the off-route prompt (`02` Screen 8). If no button is tapped within **20 s** and the driver is still off route, reroute automatically.

### 6.4 Rerouting

- Request a new route from the latest fix to the original destination, with `heading` = the GPS bearing and `heading_tolerance` 45° when speed > 5 m/s.
- At most **one reroute per 30 s**.
- Simplify the new route, reset `progressIndex` to 0, display and speak the first instruction (skip the “Head north on…” start step if the driver is already moving; show the first real action).
- Increment `rerouteCount` on the trip record.

### 6.5 Arrival

Arrived when within **50 m** of the destination, or when `progressIndex` passes the destination step’s begin index. Stop the service, show “You’ve arrived,” then the rating screen.

### 6.6 Testing without driving

Build a **replay mode** into debug builds: feed a recorded GPS track (GPX or JSON from `testdata/`) through the same `DriveState` pipeline at 1x–10x speed. Record tracks as a passenger or on foot. Android’s developer-option mock location provider is a second option for whole-app testing. Nobody should test new guidance logic for the first time as the driver.

---

## 7. Data model (Room)

```kotlin
@Entity
data class Trip(
    @PrimaryKey val id: String,
    val createdAt: Long,
    val startedAt: Long?,
    val endedAt: Long?,
    val destName: String,
    val destLat: Double,
    val destLng: Double,
    val pinVerdict: String?,      // CLOSE | ROUGHLY | WAY_OFF | null if skipped
    val pinErrorMeters: Double?,
    val traceVerdict: String?,
    val traceRatio: Double?,
    val outcome: String?,         // ARRIVED | HANDED_OFF | ENDED_EARLY
    val rating: String?,          // EASY | SOME_TROUBLE | GOT_LOST
    val offRouteCount: Int,
    val rerouteCount: Int,
)
```

Settings (DataStore): voice on/off, default activity choice, units override.

No history screen in the prototype. The table exists so testing data can be exported (a debug-only “export trips as JSON” button).

---

## 8. Test corpus

There’s no public dataset of “routes with human-judged instructions,” so build one.

1. **Known trips (about 30).** Trips the developer knows well: home to work, groceries, family, airport, a couple of long highway drives, a couple of dense downtown ones.
2. **Random trips (about 20).** Random start/destination pairs in the area, deliberately including big interchanges, roundabouts, and rural roads with missing names.
3. Fetch each route once from Stadia and save the raw JSON to `testdata/routes/` (about 50 routes × 20 credits = ~1,000 credits).
4. **Golden-file tests:** for each saved route, the simplifier’s output is written to `testdata/expected/{name}.txt`. The test fails if the output changes; a developer reviews the diff and accepts or fixes it.
5. **Review checklist** for each route on first read:
   - Would I take a wrong turn following only these instructions?
   - Is any step missing that I would need?
   - Is any step there that I wouldn’t need?
   - Are road names what the signs actually say?
   - Count of `unnamed` steps.

---

## 9. Build order

| # | Milestone | Done when |
|---|---|---|
| M0 | Setup | Stadia key works; a unit test fetches a route and prints raw maneuvers. |
| M1 | Step simplifier | Rules §4.3 implemented; corpus collected; golden files reviewed for all known trips. **Biggest risk, do first.** |
| M2 | Overview | Search → route → overview screen with colored legs and summary sentence. |
| M3 | Drive (replay) | Drive screen, location service, step advancement and voice, all working in replay mode. |
| M4 | Off route | Detection, prompt, reroute, Google Maps handoff, tested in replay with tracks that leave the route. |
| M5 | Pin and trace | Activity map style, both activities, scoring, feedback screens. |
| M6 | Rating and polish | Rating screen, trip records, debug export; first passenger-seat real-world tests. |

Pin and trace come after driving because the activities are optional, and the drive is where the riskiest assumptions are.
