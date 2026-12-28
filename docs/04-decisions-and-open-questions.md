# Wayfind: Decisions and Open Questions

## Decisions

| Decision | Choice | Why | Alternatives considered |
|---|---|---|---|
| Name | **Wayfind** | A verb; the user does the finding | Bearings (previous name) |
| Map data | **OpenStreetMap** | Full control over labels and styling, which the activities need (hiding names, stripping the map). Google’s terms restrict modifying their map and using their directions for your own live navigation. | Google Maps SDK (better data, familiar look) |
| Overlay on Google Maps | **No** | Android overlays can’t read Google Maps’ route or hide its turn-by-turn steps, so the overlay would be guessing. A floating panel over a nav screen is also more distracting, not less, and it does not reduce the safety burden. | Floating overlay over Google Maps |
| Google Maps’ role | **Fallback only**, via a navigation intent | One tap hands off to full turn-by-turn. Wayfind’s exact route can’t be passed, but restarting from the current position is what you want mid-trip. | — |
| Hosting | **Stadia Maps** (hosted Valhalla, geocoding, tiles), free plan | No homelab dependency (reliability), nothing exposed at home (security), free at prototype scale | Homelab Valhalla (earlier plan); fully on-device routing (end goal, too much work now) |
| On-device routing | **Later** | The real end goal for reliability and a wider audience, but offline map and routing data is a big job before the idea is validated | — |
| Platform | **Native Android, Kotlin** | Single developer on Android; needs background GPS and text-to-speech, both clean natively | Flutter (cross-platform, but a full rewrite later anyway); web PWA (earlier plan; can’t track location in the background) |
| iOS later | **Kotlin Multiplatform** for shared logic, new UI | Keeps the step rules and geometry code | Flutter rewrite |
| Instruction text | **Rules and templates, no LLM** | Predictable, testable, never invents a road | LLM-generated instructions |
| Road name shown | **First name Valhalla gives**; at turns the name at the transition point; at exits and forks the sign’s branch text (2026-12-27) | Valhalla already orders names the way signs read (route number first on highways, street name first on streets); simpler than ranking | Rank by road class (Interstate > US > state > street) |
| Drive screen | **One instruction at a time**, large type, spoken once, plus destination and arrival time | A list in big type still means reading while driving | Full list of steps in large type |
| Distance to next step | **Static, rounded distance** shown with each instruction and spoken once; never updates (2026-12-28) | Tells the driver roughly how long until the step (a 1 mi street vs a 9 mi highway leg) without a countdown to watch; under 2 mi to the nearest ¼ mi, then whole miles | Never shown (original spec); live distance countdown |
| Landmarks (“until you cross the river”) | **Deferred** | Feasible by intersecting the route with rivers and railways in OSM, but road names and signs cover most needs | — |
| Activity order | **Pin → Trace → Overview** | The overview doubles as the answer key | — |
| Trace feedback | **Overlay + Close / Roughly / Way off**, no numbers | “Half a mile off on average” isn’t intuitive to a regular user; per-turn feedback would need road snapping and would be noisy | Numeric score; per-segment callouts |
| Trace metric | **Symmetric mean distance** (equivalent to area between lines ÷ length) | Forgiving of a wobbly finger, scales with trip length | Fréchet distance (worst moment; stricter) |
| After going off route | **Reroute and keep giving sparse directions** if the user chooses “I’ll find my way” | A lost driver with nothing to go on starts fiddling with the phone. Choosing to keep going is already the learning moment. | Leave the user to find their own way with no instructions |
| Post-trip | **One-tap “How did you do?”** | Minimal | Debrief, traced review, exercises |
| History, skill model, fading | **Not in prototype** | Scope | 80/20 trip log with rule-based fading (proposed in the earlier chat, never confirmed) |

## Open questions

1. **Safety scope of the drive screen.** The earlier Bearings spec treated live guidance as a separate, safety-gated research track (NHTSA distraction guidance; desk, simulator, closed course, and observed on-road stages). This prototype brings a thin slice of it forward. Before anyone other than the developer and close testers drive with it: which parts of that validation path apply, and what is the minimum? At minimum: develop in replay mode, test new logic as a passenger first.
2. **Off-route buttons while moving.** Two large buttons are the right design, but tapping anything while driving is still a distraction. Options: voice commands (“find my way” / “Google Maps”), the 20-second automatic reroute already in the spec, or both. Decide after the first passenger tests.
3. **Context line on the drive screen.** On a 40-mile highway leg, the screen shows the *next* action the whole time. Would a small “On I-95 North” line under it help or add clutter?
4. **Should voice repeat?** Currently spoken once per step. A long leg might warrant one reminder shortly before the exit, but that requires distance-based timing, which the design avoids. Possibly tie it to the upcoming exit’s sign position instead.
5. **Thresholds.** Every number (100 m off-route, 10 s, 150 m jog, 1.5 km ramp limit for exit collapsing, 3% / 8% trace ratio, 15% / 35% pin ratio) is a starting point. Tune with the test corpus and real traces.
6. **Unnamed roads.** How often does OSM data in the test area produce steps with no usable name? If often, landmarks may need to come sooner.
7. **Map style.** Which Stadia base style works best with labels stripped, and how much of the label filtering survives style updates.
8. **When to go on-device.** What would trigger moving routing to the phone: more testers, an iPhone version, or a commercial plan?
9. **Stadia terms.** Confirm the free plan’s non-commercial terms cover a personal prototype with a few friends, and check current credit costs.
10. **Route history.** The earlier chat proposed a simple per-destination trip log with rule-based fading (“two good trips in a row suggests less help”). Not confirmed and not in the prototype. Revisit once the rating data exists.
