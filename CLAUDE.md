# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

A Java Swing martial arts training game ("墨影剑心" — the player fights a training dummy in a wuxia-style dojo). Java 8, Maven, no external dependencies, no tests or test framework configured. Code comments and all in-game UI text are in Simplified Chinese; keep that convention when editing.

The content/UX roadmap lives in `docs/content-expansion-and-ux-plan.md` (in Chinese): it inventories frame data, marks completed features such as `SKILL5` / 御剑诀, and tracks remaining expansion hooks such as `slashType` 2/3 arcs. Consult it before adding gameplay features.

## Commands

```bash
mvn clean compile   # build
mvn exec:java       # run the game (main class: src.GameLauncher)
```

`mvn exec:java` must be run from the project root: images are loaded at runtime via relative paths (`assets/hero.png` etc., see `ImageUtils.loadAndCleanImage` and the background load in `GamePanel`), not from the classpath.

## Code layout quirk

Source lives directly in `src/` and every class declares `package src;` — the package name is literally `src` (pom.xml sets `sourceDirectory` to `${project.basedir}/src`). New classes go in `src/` with `package src;`.

## Architecture

### GamePanel is the central hub

`GamePanel` owns the game loop thread, keyboard input (KeyListener with per-key "held" flags so skills fire once per press), the entities (`Player`, `Dummy`), the particle update list plus render snapshot, and all rendering. Entities hold a back-reference through `World` and use it as a service API for global effects:

- `spawnParticle(p)` — capped list (MAX_PARTICLES = 220)
- `triggerScreenShake(frames)`, `triggerFlash(alpha)`, `triggerHitStop(frames)`
- `addCombo()` / `resetCombo()` / `getComboCount()` — combo drives the "awakened" state (combo ≥ 15 → 1.5× damage, larger sword), checked independently by Player, Dummy, and GamePanel
- `addDamage(amount)` / `resetDps()` — training-room damage/DPS statistics
- `pushLeavesRadial(...)` — wind force on leaf particles

### Frame-based timing everywhere

The loop runs at 60 FPS with a delta accumulator (max 5 catch-up updates per iteration). All gameplay timing is expressed in frames, not milliseconds: cooldowns (`SKILL2_CD_MAX = 240` = 4s), state durations, the dummy's counter-attack cycle, particle lifetimes. 60 frames = 1 second.

### Never block the game loop

`docs/interaction-optimization-plan.md` documents two completed performance passes; its rules are standing constraints:

- No `Thread.sleep` or other blocking calls in update/combat code. Impact pauses use `gp.triggerHitStop(frames)`, which freezes player/dummy updates and the combo timer for N frames while rendering, particles, flash, and shake continue.
- Multi-hit skills are frame-driven timelines, not loops with sleeps (see SKILL3: strikes fire when `attackTimer` hits multiples of `SKILL3_STRIKE_INTERVAL`, tracked by `skill3StrikeIndex`).
- Sounds are pre-synthesized 8-bit byte buffers played through a bounded 2-thread executor with per-sound-type throttling (`SoundManager`); each audio thread reuses one open `SourceDataLine`. Add new sounds to `createSoundCache()`; never spawn ad-hoc threads per sound.
- Render objects (Font, Color, BasicStroke) that are reused every frame are cached as static finals; HUD strings are rebuilt only when the displayed value changes.
- Asset PNGs are 1024×1024 but drawn small. Load sprites with `ImageUtils.loadAndCleanImage(path, drawW, drawH)` (pre-scaled, screen-compatible); the background is pre-scaled with its overlay baked in at `GamePanel` construction. Never draw a raw full-size asset per frame.
- The loop sleeps until the next frame is due (deadline derived from the delta accumulator), not a fixed poll interval.
- `spawnParticle` is safe to call from anywhere: game-thread calls during the particle compaction sweep (and all EDT calls) are routed into a pending queue guarded by `sweepingParticles`, merged after the sweep. Particles themselves stay logic-free: `RAIN_SWORD` is visual-only — its landing damage is resolved by Player's frame timeline (`updateRainSwordStrikes`), the pattern to copy for future projectile effects.

### Threading model

Two threads touch game state: the game-loop thread (updates) and the Swing EDT (paintComponent). `GamePanel` publishes a stable particle render snapshot for the EDT; `Player.shadowHistory` is guarded with `synchronized` blocks on both sides. Keep the same ownership pattern for new shared collections.

### Combat loop between Player and Dummy

`Player` is a frame-counter state machine (`IDLE, RUN, SKILL1, SKILL2, SKILL3, SKILL4, SKILL5, DODGE, RECOVER`). Skills check range to the dummy before casting (`canCastOnDummy`), cost qi (内力), and set frame cooldowns. Tap inputs are buffered for 10 frames (`updateInputBuffer`) so presses during animations fire when castable again, and SKILL1/SKILL2 recovery windows can cancel into buffered follow-ups. SKILL5 (御剑诀, U key) spawns visual-only RAIN_SWORD particles and resolves their landing damage on Player's own frame timeline (`updateRainSwordStrikes`). The `Dummy` counters on a fixed cycle (plus an audio telegraph): warning ring → sweep strike, which the player avoids by jumping, being invincible (dodge/SKILL3), or perfect-parries by being in SKILL2's first 15 frames — that stuns the dummy (150 frames, doubled damage taken) and reflects damage. The dummy respawns via a frame timer when HP hits 0, so it's always hittable; number keys 1/2/3 switch its difficulty mode (`Dummy.setMode`). Combo milestones fire one-shot ceremonies in `GamePanel.addCombo` (15 = awakening burst, 30 = transcend burst with a latch).

### Supporting pieces

- `World` (`src/World.java`) is the service interface `GamePanel` implements; entities depend on it, not on `GamePanel` directly. Every hub method above (`spawnParticle`, `triggerScreenShake/Flash/HitStop`, combo/damage accessors, `pushLeavesRadial`, `isDebugVisible`) is declared here — adding a new global effect means adding it to `World` and implementing it in `GamePanel`.
- `SkillTimeline` (`src/SkillTimeline.java`) is a frame→event map that lifts a regular skill's hit/end/recovery/cancel-window frames out of the hardcoded state-machine `switch`. SKILL1/SKILL2 already drive their windows off a timeline. When adding a conventional skill, prefer defining a timeline plus its `perform` method over extending the main `switch`.
- `Particle` is a single class for all effects (enum `Type` + static factory methods like `createSpark`, `createDamageText`, `createTaijiSymbol`); `update(...)` returns false when the particle should be removed.
- `ImageUtils.loadAndCleanImage` strips white/gray checkerboard backgrounds from sprites via border-seeded flood fill, so source PNGs in `assets/` don't need pre-cleaned alpha.

### AGENTS.md

`AGENTS.md` is a longer, table-formatted companion covering the same architecture plus a full controls table, dummy-mode HP/cooldown numbers, and per-skill frame data. Consult it for those specifics; keep the two files consistent when architecture changes.
