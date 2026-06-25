---
name: javacall-engine-extension
description: >-
  Extending the "墨影剑心" (Ink Shadow & Sword Heart / javaCall) Java Swing wuxia
  training game — adding new martial-art skills (武功/技能/连招/终结技), characters,
  enemies, particles/VFX, HUD elements, or scenes/backgrounds, and wiring
  Gemini-generated sprite sheets into the frame-based combat engine. Use this
  WHENEVER working in the javaCall repo or touching Player.java, GamePanel.java,
  SkillTimeline.java, Particle.java, Dummy.java, ImageUtils.java or SoundManager.java;
  whenever the user mentions 墨影剑心 / javaCall, 武功 / 招式 / 连招 / 剑意 / 木桩,
  hit-stop / 慢放 / 顿帧, 起承转合, sprite 切图 / 帧图, or asks to add a skill /
  move / enemy / scene / background to this game. Encodes the package=src quirk,
  60fps frame timing, the World service interface, the Player frame-counter state
  machine, the hit-stop / slow-mo / screen-shake / combo / 剑意 systems, the
  spritesheet → normalizeFramesBottomCenter anchor pipeline, the "particles are
  visual-only, damage resolved on the entity frame timeline" contract, and the
  no-Thread.sleep / static-final-render-objects / synchronized-shared-collections
  constraints. Gives concrete step-by-step recipes for adding a 武功 and a scene.
---

# javaCall（墨影剑心）引擎扩展 Skill

一套水墨武侠 2D 动作训练游戏的扩展规范。**目标**：让后续会话能稳定地往这个引擎里加新武功、新角色、新敌人、新特效、新场景，而**不破坏手感、不破坏画风、不破坏既有契约**。

游戏说明：玩家在水墨道场对一根训练木桩练剑；Java 8 + Swing/Java2D + Maven，无外部依赖，无测试框架，所有注释与游戏内文字用**简体中文**。

## 何时用本 Skill

在 javaCall 仓库里做任何**内容扩展或手感/视觉改动**时都用它，尤其是：
- 加/改武功、连招、派生段、终结技、剑意机制；加角色动作帧、敌人、投射物。
- 接入 Gemini 生成的 sprite sheet（切图、锚点、去背景）。
- 改 hit-stop / 慢放 / 震屏 / 连击 / HUD / 输入缓冲等反馈。
- 加/换场景、背景、地面、暗场遮罩、落叶等环境。

## 黄金法则（违反任一条都会出问题，先记住）

1. **包名永远是 `package src;`**，源码直接放 `src/`（`pom.xml` 把 sourceDirectory 设成 `src`）。新类也放 `src/`。
2. **一切战斗时间用帧，60 帧 = 1 秒**。冷却/时长/弹道/粒子寿命全是帧数。
3. **绝不在 update/技能/命中逻辑里 `Thread.sleep`**。停顿用 `World.triggerHitStop(frames)`，慢放用 `World.triggerSlowMo(frames)`。
4. **粒子只表现，不结算伤害**。伤害由实体（Player/Dummy）在自己的帧时间线里结算。御剑诀/万剑归宗的飞剑是范本：粒子飞行+插地是视觉，命中由 `Player.updateRainSwordStrikes` 的落点计时槽结算。
5. **多段攻击是帧时间线，不是循环+sleep**。看 SKILL3 飞影斩：`attackTimer` 命中 `SKILL3_STRIKE_INTERVAL` 倍数时触发一击。
6. **每帧复用的 Font/Color/BasicStroke 必须 `static final`**；HUD 字符串只在显示值变化时重建。素材在加载期一次性预缩放，绘制只做小图 blit。
7. **跨线程共享集合双侧 `synchronized`**（游戏循环线程 vs Swing EDT）。范本：`Player.shadowHistory`、`GamePanel` 的粒子 `pendingParticles`/渲染快照。
8. **改完必须 `mvn clean compile` + `mvn exec:java` 实机看**（须在项目根目录运行，资源走相对路径）。手感/视觉改动不能只看代码下结论——截图存 `captures/`。

详见 [references/contracts-and-gotchas.md](references/contracts-and-gotchas.md)（含本项目几个**反直觉的坑**：木桩 `applyKnockback` 是空操作、`currentCancelWindowFrames` 是死字段、本机中文输入法会抢键导致截图测试失败等）。

## 引擎心智模型（一句话各一层）

| 层 | 文件 | 职责 |
|---|---|---|
| 启动 | `GameLauncher` | 建 JFrame、塞 GamePanel、启动循环 |
| 中枢/循环/渲染 | `GamePanel`（实现 `World`） | 60fps 循环线程、键盘输入、实体、粒子更新+渲染快照、屏幕特效、HUD、统计 |
| 服务接口 | `World` | 实体向中枢申请全局效果：`spawnParticle / triggerScreenShake / triggerHitStop / triggerSlowMo / triggerFlash / addCombo / 统计 / pushLeavesRadial` |
| 玩家 | `Player` | 帧计数状态机（IDLE/RUN/SKILL1..7/DODGE/RECOVER）、资源（内力 qi / 剑意 swordIntent）、技能执行、伤害结算、动画选帧、残影 |
| 敌人 | `Dummy` | 木桩：受击、反击循环、招架、眩晕、复活、1/2/3 档位（**固定不位移**） |
| 技能时间线 | `SkillTimeline` | frame→事件映射（hit/end/recover/cancel 窗口）。SKILL1/SKILL2 已纯时间线驱动 |
| 特效 | `Particle` | 单类 + enum Type + 工厂方法；`update()` 返回 false 即移除 |
| 素材 | `ImageUtils` | 去白底泛洪、切帧、`normalizeFramesBottomCenter` 统一等比+底部基线锚点 |
| 音效 | `SoundManager` | 预合成 8-bit PCM 缓存 + 2 线程池 + 按类型节流 |

完整子系统与确切代码位置见 [references/architecture.md](references/architecture.md)。

## 两个核心配方

加武功、加场景是最常见的两类任务，已写成可照做的步骤清单：

- **加一个新武功（技能）** → [references/add-skill-recipe.md](references/add-skill-recipe.md)
  逐方法列出要改的点：键位→`keySkillN`→`trySkillN`→`startSkill`→状态机分支或 `SkillTimeline`→`getActiveSkillFrame` 选帧→`triggerHitEffects`/伤害→`recordHit`+起承转合→HUD 槽位→`spawnCastLabel`→音效。含常量表（射程/冷却/资源）。
- **加场景/背景/环境** → [references/add-scene-recipe.md](references/add-scene-recipe.md)
  背景预缩放+烘焙遮罩、`GROUND_Y`、暗场 dim mask、落叶/风压、接地投影、与视觉风格规范对齐。

## 先设计、再写码

动手前先按模板写规格，避免边写边改：
- 新武功：填 [templates/skill-spec.md](templates/skill-spec.md)（章法定位/资源/射程/时间线/帧图/伤害/反馈/失败提示/验收）。
- 新角色：按 [references/asset-pipeline.md](references/asset-pipeline.md) 的角色设定表 + Gemini 提示词规格出图，再接入。

## 配套设计文档（深背景，按需查）

本仓库 `docs/` 已积累成体系，**改之前先查对应文档核对数值/约束**：
- `docs/content-expansion-and-ux-plan.md` — 帧数据表、内力/剑意经济、内容路线（**加武功前必读，核对命中帧与数值**）。
- `docs/gameplay-and-combo-design.md` — 起承转合连招系统、套路、剑意设计。
- `docs/runtime-feel-and-physics-optimization.md` — hit-stop 分级、慢放、击退/碎屑、飞剑弹道的设计与已实施项。
- `docs/character-animation-consistency-plan.md` — 角色形象连贯性（锚点/缩放）的根因与已落地修复。
- `docs/visual-style-guide-and-art-spec.md` — 水墨·金石视觉规范（色板/字体/母题）+ UI 素材需求。
- `docs/asset-generation-prompts-for-gemini.md` — 给 Gemini 的角色 sheet 提示词与交付规格。
- `docs/interaction-optimization-plan.md` — 两轮性能优化的强制规则（标准约束）。
- `AGENTS.md` / `CLAUDE.md` — 架构总览、控制表、各招帧数据。

## 验收（每次扩展收尾都做）

1. `mvn clean compile` 通过。
2. `mvn exec:java` 实机跑，按 [references/add-scene-recipe.md] 末尾或 add-skill 末尾的检查问题逐条看：人物是否完整不丢头/脚/剑尖、是否下沉漂移、命中帧与伤害帧是否一致、粒子是否遮挡主体、输入是否只触发一次、失败提示是否清楚、循环是否仍稳（F3 看 FPS/loop ms）。
3. 截图/录屏入 `captures/<任务名>/`，结论给观察证据。
