# Interaction Optimization Plan

## Current Experience

Running `mvn exec:java` opens the Swing game window successfully. Movement, normal attack, parry skill, and ultimate skill are all playable, but the martial-art actions feel noticeably choppy when heavy hit effects are triggered.

The most obvious freeze happens during `L` / `SKILL3` (`飞影斩`). The character teleports and strikes, but each strike has a hard pause instead of a smooth animated hit-stop. `K` / parry feedback can also freeze briefly when a perfect parry is triggered.

## Primary Cause

The game loop runs on `GamePanel.gameThread`. `player.update(dummy)` and `dummy.update(player, this)` execute inside that loop once per frame.

Before optimization, combat code used blocking sleeps inside gameplay logic:

- `Player.performOmniStrike(...)` sleeps `40ms` for normal strikes and `80ms` for the final strike.
- `Dummy.triggerParry(...)` sleeps `80ms` after parry impact.

At 60 FPS, one frame has about `16.67ms`. A `40ms` sleep skips more than two frames, and an `80ms` sleep skips almost five frames. `SKILL3` repeats this across 14 strikes, so the intended impact pause becomes visible frame freezing.

## Secondary Causes

1. `SoundManager.playSound(...)` creates a new `Thread`, opens a new `SourceDataLine`, synthesizes audio, writes, drains, and closes for every sound effect. Multi-hit skills call `omni` and `hit` repeatedly, which can create many short-lived audio threads.
2. `SKILL3` spawns many particles, slash lines, damage texts, wood chips, sparks, and shadow frames in bursts. The current `CopyOnWriteArrayList` is convenient, but it is inefficient for frequent add/remove workloads.
3. Rendering allocates many short-lived objects per frame, including new `Color`, `BasicStroke`, `Font`, `Graphics2D` clones, and alpha composites. This is acceptable at small scale, but it amplifies stutter during particle-heavy skills.
4. The game loop only processes one update when `delta >= 1`; after a long stall it drops accumulated time instead of recovering predictably. That makes freezes feel uneven.

## Optimization Direction

### P0: Remove Blocking Sleeps

Replace direct `Thread.sleep(...)` in combat logic with non-blocking state:

- Add `hitStopFrames` or `timeScaleFrames` to `GamePanel`.
- During hit-stop, keep repainting and UI effects active.
- Either pause only actor motion or slow combat updates with a time scale, instead of sleeping the whole game loop.

Expected effect: `SKILL3` still feels heavy, but the window keeps rendering, particles keep fading, input feels less dead, and cooldown/HUD remain responsive.

### P1: Rewrite SKILL3 as a Timeline

Make `SKILL3` a frame-driven sequence instead of doing all impact work inside a blocking strike call:

- Store `skill3StrikeIndex`.
- Trigger one strike on scheduled frames such as `12, 24, 36...`.
- Use `attackTimer` to drive position, slash angle, body visibility, screen flash, and damage.
- Add short impact freeze through `hitStopFrames`, not `Thread.sleep`.

Expected effect: the ultimate becomes readable and cinematic without causing hard freezes.

### P1: Make Audio Reusable

Change `SoundManager` from one-thread-per-sound to a small reusable audio path:

- Pre-generate byte buffers for each sound type once.
- Play sounds through a bounded `ExecutorService` or simple sound queue.
- Drop or coalesce repeated `omni`/`hit` sounds when the same sound is already playing too densely.

Expected effect: fewer thread spikes during multi-hit attacks.

### P2: Make Particles Cheaper

Improve particle management after the blocking issue is fixed:

- Replace `CopyOnWriteArrayList` with `ArrayList` and iterate backward for removals, because updates happen on one game thread.
- Add a particle cap, for example `MAX_PARTICLES = 220`.
- Reduce leaf spawn rate during heavy skills or skip leaf force checks when leaf count is high.

Expected effect: stable frame time during long fights and repeated skill spam.

### P2: Cache Render Objects

Cache frequently reused `Font`, `Color`, `Stroke`, and possibly pre-rendered text styles where practical. Keep this scoped; do not refactor all drawing before the main freeze is fixed.

Expected effect: less garbage collection pressure during effect-heavy scenes.

## Recommended Next Implementation Order

1. Remove `Thread.sleep` from `Player.performOmniStrike` and `Dummy.triggerParry`.
2. Add a `GamePanel.triggerHitStop(int frames)` mechanism.
3. Convert `SKILL3` into a non-blocking timeline using `attackTimer` and strike index.
4. Add a simple FPS/frame-time overlay for debugging.
5. Optimize `SoundManager` thread creation and audio buffer reuse.
6. Replace `CopyOnWriteArrayList` particles with a single-threaded particle list.

## Acceptance Criteria

- Pressing `L` no longer freezes the full window between strikes.
- HUD, flash, particles, and screen shake continue rendering during impact pauses.
- Repeated `J/K/L` presses do not create visible second-long stalls.
- The ultimate remains powerful: short hit-stop is preserved, but implemented as controlled animation timing rather than thread sleep.

## Implementation Status

Completed on 2026-06-12:

- `Player.performOmniStrike(...)` no longer calls `Thread.sleep(...)`; it now triggers non-blocking hit-stop through `GamePanel.triggerHitStop(...)`.
- `Dummy.triggerParry(...)` no longer blocks the game loop; parry impact also uses hit-stop.
- `SKILL3` now tracks `skill3StrikeIndex` and triggers strikes from the frame timeline.
- `SoundManager` pre-generates sound buffers and uses a bounded audio executor instead of creating one new sound thread per play request.
- Particle storage now uses a capped `ArrayList` update list plus a stable render snapshot for the EDT.
- High-frequency render objects in particles, HUD, player weapon drawing, and dummy warnings are cached where practical.
- A lightweight FPS / loop-time / hit-stop overlay is visible in the top-right corner for future tuning.

## Deep Optimization Pass 2

Completed on 2026-06-13. These are standing constraints for future changes.

### Image pipeline (largest win)

All three asset PNGs are 1024x1024 but drawn far smaller (hero 120x120, dummy
120x180, background 800x380). Previously every frame re-sampled the megapixel
sources — the hero up to three sub-rect draws (torso + legs) per body, times
every after-image shadow; the background a full 1024->800x380 scale per frame.

- `ImageUtils.loadAndCleanImage(path, drawW, drawH)` pre-scales sprites once at
  load to 2x draw size (Retina-sharp) into screen-compatible translucent images.
  Use this overload for any new sprite; never draw a raw 1024px asset per frame.
- The background is pre-scaled once in the `GamePanel` constructor via
  `ImageUtils.scaleToCompatible(...)` with the per-frame ink-gray overlay baked
  in, so `drawBackground` is a 1:1 blit.

### Game loop pacing

The loop previously slept a fixed 2ms per iteration (~500 wakeups/sec busy-poll).
It now sleeps until the next frame is due, derived from the delta accumulator
(`(1 - delta) * drawInterval`, minus 1ms slack); sleep jitter is absorbed by the
accumulator. Idle CPU drops accordingly. Keep this deadline-based pattern.

### Particle list maintenance

`GamePanel.update` compacts survivors in place (write-index sweep + single
`subList(...).clear()` tail truncation) instead of per-element `remove(i)`
array shifts. `spawnParticle` is now guarded by `sweepingParticles`: calls from
the EDT, or calls made while the particle compaction sweep is active, are routed
through `pendingParticles` and merged after the sweep. Future particle-chain
effects must still call `GamePanel.spawnParticle`; they must not mutate
`particlesUpdate` directly.

### Audio line reuse

Each of the two audio executor threads keeps one open `SourceDataLine` in a
`ThreadLocal` (opening a line costs milliseconds). On playback error the line
is closed and discarded for rebuild on next use. Lines are daemon-thread owned
and reclaimed at JVM exit.

### Allocation hygiene

- Constant `Color`s / `GradientPaint`s used every frame are static finals
  (GamePanel HUD/ground/mask, Player sword, Dummy sweep/HP bar). Colors with
  per-frame dynamic alpha still allocate; that is acceptable.
- HUD strings (damage, DPS, max combo, qi, combo counter, cooldown seconds)
  rebuild only when the displayed value changes, not every frame.
- The LEAF particle draw uses transform save/restore instead of cloning a
  `Graphics2D` per leaf per frame (up to 90 leaves).

### Behavior fixes folded into this pass

- `Dummy.takeDamage` starts the respawn timer only on the alive->broken
  transition; hitting an already-broken dummy no longer postpones respawn
  forever (it still counts damage/combo, by design).
- `Dummy.triggerParry` applies reflect damage before entering the stunned
  state. Previously the freshly-set stun doubled the reflect (60 actual vs 30
  displayed); now applied damage matches the floating text, and the stun is
  skipped if the reflect breaks the dummy.
