# Wayfind: Concept

## The problem

Turn-by-turn navigation is a capacity-decaying tool. It is excellent at getting someone to a destination, and in doing so it takes over every spatial decision: where the destination is, which way to go, which road to take, when to turn. People who rely on it heavily tend not to build a mental map of the places they drive through, even after many trips.

Wayfind is meant to be capacity-conducive. The user does the spatial work where it is safe to do it, and the app checks, corrects, and backs off.

## Principles

1. **Learn while parked, not while driving.** The thinking-heavy activities (guessing, tracing, studying the route) happen before the trip. The drive itself should ask nothing new of the driver.
2. **Road-level guidance, not turn-level.** “Take I-95 north” rather than “In 400 feet, keep right.” Instructions name roads, exit numbers and signs, which are things the driver can see in the world.
3. **Never mislead.** Sparse is fine; wrong is not. Every instruction is anchored to something unambiguous (a road name, an exit number, sign text), never to a distance alone. A rough, fixed distance (“in 6 mi”) may accompany an instruction, but nothing counts down.
4. **Glanceable or not at all.** The ideal is that the driver never looks at the phone. If they do glance, they see one instruction, the destination, and the arrival time.
5. **A safety net is always one tap away.** Going off route triggers a clear prompt with a bail-out to Google Maps. Nobody is left stranded to prove a point.
6. **Keep it simple.** No LLM-generated text, no scoring systems people have to interpret, no history or skill modeling in the prototype.

## The prototype in one flow

1. **Choose a destination** (address search).
2. **Optional: Pin it.** Tap where you think the destination is. See how close you were.
3. **Optional: Trace it.** Draw the route you’d take with your finger. See your line over the real route, rated close, roughly, or way off.
4. **Overview.** The route drawn as three to five colored legs, each labeled with its road, plus a one-line text summary (“Mostly I-95, about 40 miles, then right onto US-1”). This is also the answer key for steps 2 and 3. Users who skip both activities land here directly.
5. **Drive.** One instruction at a time in very large type, spoken once when it changes. A rough distance to the step, fixed when it appears (“In 6 mi”). Destination and arrival time always visible. No map, no countdown.
6. **Off route.** If the driver leaves the route, a clear visual alert with two big buttons: **I’ll find my way** (quietly reroutes and keeps giving sparse instructions) or **Take me to Google Maps** (hands off to Google Maps turn-by-turn navigation).
7. **Arrive.** “How did you do?” One tap. Done.

## What the prototype is not

- Not a full navigation app. No lane guidance, traffic, alternatives, or speed limits.
- No route history, skill model, fading of help, or progress tracking. (These were in the earlier Bearings spec and are deferred.)
- No post-trip debrief or exercises beyond the one-tap rating.
- No landmark-based instructions (“until you cross the river”) yet. Road names and signs first.
- No iPhone version.
- No server of our own. Routing, geocoding and map tiles come from Stadia Maps.

## Relationship to the earlier Bearings spec

The earlier spec split the product into **Phase 1: Plan** (pre-trip learning, hand off to another app for the drive) and **Phase 2: Go** (Wayfind’s own silent live guidance, treated as a separate, safety-gated research track). This prototype pulls a very thin slice of Phase 2 forward: sparse text guidance plus off-route detection, with Google Maps always available as the fallback. That is a deliberate scope change and is flagged in `04-decisions-and-open-questions.md`. The earlier safety framework (NHTSA distraction guidance, staged validation) still applies before anyone other than the developer and close testers drives with it.
