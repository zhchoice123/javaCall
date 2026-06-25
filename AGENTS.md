# AGENTS.md — javaCall

This file provides guidance to AI coding agents working with the `javaCall` repository.

## Project Overview

`javaCall` (artifactId: `java-call`, version `1.0.0-SNAPSHOT`) is a Java Swing martial-arts training game titled **"墨影剑心"** (Ink Shadow & Sword Heart). The player controls a sword-wielding character in a wuxia-style dojo and fights a training dummy. The game currently features five skills, Q/E side dodges, parry/counterplay, combo-driven awakened and transcend states, particle effects, screen shake, dummy difficulty modes, and procedurally synthesized 8-bit audio.

- **Language**: Java 8
- **Build tool**: Maven 3.x
- **External dependencies**: None
- **Tests**: None (no test framework configured)
- **All code comments and in-game UI text are in Simplified Chinese** — preserve this convention when editing.

## Build and Run Commands

Build:
```bash
mvn clean compile
```

Run (must be executed from the project root):
```bash
mvn exec:java
```

`mvn exec:java` must run from the project root because the game loads image assets via relative file-system paths (`assets/hero.png`, `assets/dummy.png`, `assets/ink_background.png`) at runtime, not from the classpath. See `ImageUtils.loadAndCleanImage` and `GamePanel` background loading.

## Project Structure

```text
assets/         Image resources (PNG sprites and background)
src/            Java source files (flat, not Maven standard layout)
pom.xml         Maven build configuration
docs/           Design and planning documents
```

### Source layout quirk

Source files live directly in `src/` and **every class declares `package src;`** — the package name is literally `src`. `pom.xml` sets `<sourceDirectory>${project.basedir}/src</sourceDirectory>`. When adding new classes, place them in `src/` with `package src;`.

### Key classes

| Class | Responsibility |
|-------|----------------|
| `GameLauncher` | Entry point. Creates the Swing `JFrame`, adds `GamePanel`, and starts the game loop. |
| `GamePanel` | Central hub and `World` implementation. Owns the game-loop thread, keyboard input, entity list, particle update list, stable render snapshot, rendering, screen effects, and statistics. |
| `World` | Small service interface used by entities so `Player`/`Dummy` do not depend directly on all `GamePanel` internals. |
| `Player` | Player entity. Frame-counter state machine (`IDLE`, `RUN`, `SKILL1`, `SKILL2`, `SKILL3`, `SKILL4`, `SKILL5`, `DODGE`, `RECOVER`). Handles movement, skill casting, input buffering, dodge logic, sword rendering, and shadow-frame afterimages. |
| `SkillTimeline` | Frame-event helper for regular skill timelines, currently used by `SKILL1` and `SKILL2` hit/end/recovery windows. |
| `Dummy` | Training dummy entity. Opponent with HP, hit reaction, knockback, counter-attack cycle, stun state, respawn timer, and 1/2/3 difficulty modes. |
| `Particle` | Unified particle effect system. Single class with `enum Type` and static factory methods (`createSpark`, `createDamageText`, `createTaijiSymbol`, `createRainSword`, `createLeaf`, etc.). |
| `ImageUtils` | Loads PNGs from disk and removes white/gray checkerboard backgrounds via border-seeded flood fill so sprites do not need pre-cleaned alpha. |
| `SoundManager` | Procedural 8-bit audio. Pre-synthesizes byte buffers and plays them through a bounded 2-thread executor with per-sound-type throttling. |

## Technology Stack and Runtime Architecture

- **Graphics**: Java 2D (`javax.swing.JPanel`, `java.awt.Graphics2D`)
- **Audio**: `javax.sound.sampled` with programmatically generated PCM byte buffers (8-bit, 8 kHz, mono)
- **Threading model**:
  - **Game-loop thread** (`GamePanel` implements `Runnable`) — runs at 60 FPS, handles all entity updates and particle physics.
  - **Swing EDT** — handles `paintComponent` rendering.
  - `GamePanel` updates particles on the game thread and publishes a stable render snapshot for the EDT; `spawnParticle` routes EDT calls and particle-sweep calls through `pendingParticles`; `Player.shadowHistory` is guarded with `synchronized` blocks on both sides.

### Game loop details

- Runs at a fixed 60 FPS with a nanosecond delta accumulator.
- Max 5 catch-up updates per frame to prevent spiral-of-death.
- All gameplay timing is expressed in **frames**, not milliseconds (60 frames = 1 second).
- Cooldowns, state durations, counter-attack cycles, and particle lifetimes are all frame counts.

## Code Style and Conventions

- **Package**: Always `package src;`.
- **Language for comments and UI text**: Simplified Chinese. Keep existing Chinese strings and add new comments in Chinese.
- **Magic numbers for timing**: Frame counts are used everywhere; 60 frames = 1 second.
- **Render object caching**: Reusable `Font`, `Color`, `BasicStroke`, and other `Graphics2D` objects that are used every frame must be declared as `private static final` constants. Do not allocate new ones inside `paintComponent` or `update` hot paths.
- **No blocking in game loop**: This is a standing hard constraint.
  - Never use `Thread.sleep` inside `update`, combat, or entity logic.
  - Impact pauses must use `gp.triggerHitStop(frames)`, which freezes player/dummy updates and the combo timer while rendering, particles, flash, and shake continue.
  - Multi-hit skills must be frame-driven timelines (e.g., `SKILL3` triggers strikes when `attackTimer` hits multiples of `SKILL3_STRIKE_INTERVAL`), not loops with sleeps.
  - Never spawn ad-hoc threads per sound; route all audio through `SoundManager.playSound(...)`.

## Architecture Patterns

### GamePanel as service hub

`GamePanel` exposes APIs used by entities and particles for global effects:
- `spawnParticle(p)` — capped list (`MAX_PARTICLES = 220`); calls from the EDT or during particle compaction are merged through `pendingParticles`
- `triggerScreenShake(frames)`, `triggerFlash(alpha)`, `triggerHitStop(frames)`
- `addCombo()` / `resetCombo()` / `getComboCount()` — combo drives the "awakened" state (combo ≥ 15 → 1.5× damage, larger sword)
- `addDamage(amount)` / `resetDps()` — training-room damage/DPS statistics
- `pushLeavesRadial(...)` — wind force on leaf particles

### Player state machine

`Player` is a frame-counter state machine. Skill transitions happen on specific `attackTimer` frames:
- `SKILL1` (沧海横流): hits on frame 8, ends at frame 18, then 6 recovery frames; last 3 recovery frames can cancel into a new skill
- `SKILL2` (太极化万物): hits on frame 10, ends at frame 28, then 8 recovery frames; first 15 active frames are the parry window
- `SKILL3` (飞影斩): 14 strikes triggered at 7-frame intervals, ends at `SKILL3_FINISH_FRAME`
- `SKILL4` (墨影瞬杀): hits on frame 7, ends at frame 16
- `SKILL5` (御剑诀): starts swords at frame 20, then one sword every 4 frames for 6 swords; visual `RAIN_SWORD` particles are damage-free, while `Player.updateRainSwordStrikes` resolves landing damage
- `DODGE`: interpolation over `DODGE_DURATION` frames with easing, followed by short recovery; Q targets the dummy's left side and E targets the right side

Tap inputs are buffered for 10 frames while the player is in a non-castable state, then replayed when the state returns to `IDLE`/`RUN` or a recovery cancel window opens. Keep new input behavior single-press based; do not reintroduce held-key auto-cast.

### Dummy combat loop

The `Dummy` counters on a fixed cycle:
1. `counterAttackCooldown` counts down (240 frames = 4 seconds).
2. When zero, `warningTimer` = 30 frames (red warning ring + "危!" text).
3. When warning ends, `strikeTimer` = 12 frames (sweep strike).
4. On strike frame 8, collision is checked. If the player is grounded and in range:
   - If invincible (dodge or `SKILL3`) → miss.
   - If in `SKILL2` and `attackTimer < 16` → **perfect parry**: dummy stunned for 150 frames, damage taken doubled, reflect damage dealt.
   - Otherwise → player knocked back and combo reset.
5. When HP hits 0, `respawnTimer` = 72 frames, then HP refills to max.

Dummy modes:
- `1` / `MODE_TRAINING`: 100 HP, 240-frame counter cooldown, 30-frame warning.
- `2` / `MODE_IRON`: 300 HP, 180-frame counter cooldown, 22-frame warning.
- `3` / `MODE_STILL`: 100 HP, no counter-attacks.

### Sound system

`SoundManager` pre-generates byte arrays for each sound type in a static cache. Playback is submitted to a bounded `ThreadPoolExecutor` (2 threads, queue of 8, discard policy). Per-sound throttling prevents overlapping identical sounds. Supported types: `slash`, `parry`, `stun`, `hit`, `omni`, `qi_empty`, `parry_boom`, `ready`, `warning`.

## Testing

There is **no test framework** configured in this project. There are no unit tests, integration tests, or test directories. Validation is done by running the game with `mvn exec:java` and observing behavior.

## Controls (for manual verification)

| Key | Action |
|-----|--------|
| `A` / `D` or `←` / `→` | Move left / right |
| `Space` | Jump |
| `J` | Skill 1: 沧海横流 |
| `K` | Skill 2: 太极化万物 (costs 20 qi, 4s cooldown) |
| `L` | Skill 3: 飞影多重瞬斩 (costs 80 qi, 10s cooldown) |
| `I` | Skill 4: 墨影瞬杀 (costs 40 qi, 6s cooldown) |
| `U` | Skill 5: 御剑诀 (costs 40 qi, 6s cooldown) |
| `Q` | Dodge to the dummy's left side |
| `E` | Dodge to the dummy's right side |
| `1` / `2` / `3` | Switch dummy mode: training / iron / still |
| `R` | Reset damage statistics |
| `F3` | Toggle debug overlay |

## Asset Loading

Sprites are loaded via `ImageUtils.loadAndCleanImage(String path)` which reads from the working directory at runtime. The flood-fill algorithm removes white/gray checkerboard backgrounds by seeding from image borders. Do not assume the returned `BufferedImage` has pre-baked alpha; the utility handles it.

## Important Files for Agents

- `pom.xml` — build config, Java 8 target, main class `src.GameLauncher`
- `docs/interaction-optimization-plan.md` — documents a completed performance pass; its rules (no blocking sleeps, frame-driven timelines, cached render objects, bounded audio executor) are standing constraints
- `CLAUDE.md` — additional agent guidance (may overlap with this file)
