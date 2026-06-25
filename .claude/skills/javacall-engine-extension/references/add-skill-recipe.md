# 配方：新增一个武功（技能）

照这个清单逐点接线即可。先读 `docs/content-expansion-and-ux-plan.md` 核对帧数据与数值经济，再动手。
行号会随代码漂移，**用 grep 定位符号**而非记行号。

## 0. 先填规格表
用 [../templates/skill-spec.md](../templates/skill-spec.md) 写清：章法定位（起/承/转/合）、键位、资源（内力/剑意/冷却/觉醒门槛）、
射程、时间线（起势/命中/结束/恢复/取消窗口帧）、帧图布局、伤害（基础/多段/觉醒倍率/剑意加成）、
位移、反馈（粒子/音效/飘字/hit-stop/slow-mo/震屏）、失败提示、验收关键帧。

## 1. 选实现路径

| 路径 | 适用 | 范本 |
|---|---|---|
| **A. 时间线驱动**（首选） | 单段或简单多事件的常规技能 | SKILL1/SKILL2：`TIMELINES.put` + `addEvent(frame,"hit")`，状态机里通用处理 |
| **B. 自定义 switch 分支** | 多段连击、蓄力、投射物、复杂位移 | SKILL3 飞影斩（14 连击）、SKILL5 御剑诀（飞剑雨） |

能用 A 就用 A——它把命中帧/结束帧/恢复帧/取消窗口集中在一处，不膨胀状态机。

## 2. 八个接线点（按顺序）

### ① 状态枚举（如需新状态）
`Player.State` 现有 `IDLE, RUN, SKILL1..SKILL7, DODGE, RECOVER`。新技能通常**复用一个 SKILLn 槽**或新增 `SKILL8`。
若新增枚举值，记得在所有 `switch(state)` 里补分支（update 主 switch、`getActiveSkillFrame`、`drawHUD` 状态文案、`getSwordAngleForState` 等——grep `case SKILL` 找全）。

### ② 键位 → keySkillN（GamePanel）
`GamePanel.keyPressed`：仿照 `VK_J→keySkill1 … VK_O→keySkill7`（带 `skillNHeld` 去重，保证“按一次触发一次”）；`keyReleased` 复位 `held`。
新键同样在 `Player` 加 `public boolean keySkillN;`。

### ③ 派发：keySkillN → trySkillN（Player.update）
`Player.update` 先调 `updateInputBuffer()`，随后在 **IDLE 与 RUN** 两段输入处理里把 `keySkillN` 派给 `trySkillN(dummy)`（grep `trySkill1(dummy)` 看这两段）。新技能在两段都补一行派发。

### ④ trySkillN：施放校验与起手（Player）
照抄 `trySkill2` 结构：
```java
private void trySkillN(Dummy dummy) {
    if (skillNCD > 0) return;                                   // 冷却
    if (!canCastOnDummy(dummy, SKILLN_CAST_RANGE, faceReq)) {   // 射程(+是否需面向)
        rejectSkillCast(SKILLN_CAST_RANGE); return;             // 统一失败提示(已去重节流)
    }
    if (qi < COST) { keySkillN = false;
        world.spawnParticle(Particle.createSpecialText(x+width/2-30, y-45, "内力不足!", Color.RED));
        SoundManager.playSound("qi_empty"); return; }
    qi -= COST;                                                 // 扣资源
    // 剑意"蓄势"增益示例：if (swordIntent>=50){ swordIntent-=30; 强化…; }
    startSkill(State.SKILLN);                                   // 进入状态、attackTimer=0、清按键标志
    skillNCD = SKILLN_CD_MAX;                                   // 设冷却(无冷却技能跳过)
    spawnCastLabel(40, 45, "招式名!", new Color(r,g,b));        // 招式名飘字(已节流18帧防重影)
    recordHit("X");                                            // 见⑦：登记章法(起承转合)
    SoundManager.playSound("slash");
}
```
- 失败提示统一走 `rejectSkillCast`/`showHint`（已做去重节流，**别再裸 spawn 飘字**，否则连点会糊成一团）。
- 招式名飘字统一走 `spawnCastLabel(offsetX, aboveY, text, color)`（节流），不要裸 `createSpecialText` 到 y-45。
- 终结技/奥义可不设独立 CD，改用资源门槛（如 SKILL7 万剑归宗要求 `swordIntent==100 && combo>=15`，可用性在 `GamePanel.update` 检测并亮 HUD）。

### ⑤ 帧推进与命中

**路径 A（时间线）**：在 `Player` 的静态 `TIMELINES` 块加
```java
SkillTimeline tN = new SkillTimeline(endFrame, recoveryFrames, cancelWindowFrames);
tN.addEvent(hitFrame, "hit");
TIMELINES.put(State.SKILLN, tN);
```
再在 update 主 switch 仿照 `case SKILL2`：`attackTimer++` → 遇 `"hit"` 事件调 `performSkillN(dummy, isAwakened)` → `attackTimer>=tl.endFrame` 时 `transitionToRecover(tl.recoveryFrames)`。

**路径 B（自定义）**：新增 `case SKILLN:`，自己按 `attackTimer` 推进。多段连击用“`attackTimer` 命中固定间隔的倍数触发一击”（看 SKILL3 的 `SKILL3_STRIKE_INTERVAL`/`skill3StrikeIndex`）。投射物看 SKILL5：每隔 `SKILL5_SWORD_INTERVAL` 帧 `spawnRainSword`，命中由 `updateRainSwordStrikes` 的落点计时槽结算——**粒子只飞、不结算**。

### ⑥ 命中结算与打击感（performSkillN / 命中分支）
命中时优先复用 `triggerHitEffects(dummy, dmg, isAwakened)`：它已做**按伤害分级**的 hit-stop / 震屏 / 木屑碎屑 / 木桩摆幅 / 飘字。
重击/终结另叠：`world.triggerHitStop(n)`（终结技 7~10）、`world.triggerSlowMo(n)`（完美招架/终结 6~10）、`world.triggerScreenShake(n)`。
- `dummy.takeDamage(dmg)`（眩晕期自动 ×2）；觉醒（`world.getComboCount()>=15`）伤害 ×1.5，按现有写法 `isAwakened ? hi : lo`。
- 木桩**固定不位移**：`applyKnockback` 是空操作，份量靠 `takeDamage` 的摆幅（已随伤害分级）表现，别试图让木桩滑动。

### ⑦ 连击与起承转合（recordHit + isComboChapterActive）
命中或施放时 `world.addCombo()` 累加连击；`recordHit("标记")` 登记到 `hitHistory`。
章法点亮看 `Player.isComboChapterActive`：起=J1/J2/J3、承=H、转=K/I/U/K_PARRY、合=L/O。
新技能选一个章法标记并在 `isComboChapterActive` 的对应分支加上你的标记，HUD 的「起承转合」印章才会点亮。
剑意：命中按 `swordIntent = Math.min(MAX_SWORD_INTENT, swordIntent + n)` 累加（`MAX_SWORD_INTENT=100`）。

### ⑧ 选帧渲染（getActiveSkillFrame）+ HUD 槽位
- **选帧**：在 `Player.getActiveSkillFrame` 加 `case SKILLN`，按 `attackTimer` 选预备/命中/收势帧（理想是绑定时间线的 hit/end 帧，让命中帧恰好播命中姿势）。手绘帧已由 `normalizeFramesBottomCenter` 统一锚点，**不要再在 `draw()` 里加 squash/tilt**（只允许纯位移 bobY）。
- **HUD 槽位**：`GamePanel.drawHUD` 里技能槽是 `for i in 0..N-1` 的循环，按 `i` 填 `key`/`name`/`cdPercent`/`cdStr`，并在 readyFlash 链与（如带 CD）`hudCdNTenths/Str` 缓存里补 `i==新`。
  加槽必须**重算右对齐布局**（已验证的公式）：每槽 `slotW=55`、间隔 15 → N 槽跨度 `= N*55 + (N-1)*15`。让右缘不变即 `startX = WIDTH - 跨度 - 20`，并把资源条 `barW` 设为该跨度。例：7 槽跨度 475（`startX=WIDTH-495`）；8 槽跨度 545（`startX=WIDTH-565`、`barW=545`）。`WIDTH=800` 时 8 槽刚好放下、右缘仍在 780。
  别忘了 `GamePanel` 的 `skillNHeld` 去重标志（keyPressed/keyReleased）、`Player.onSkillReady` 的 `case`、CD 与 readyFlash 的递减、以及 HUD 状态文案 `switch(player.state)` 的新 `case`。

## 3. 资源/帧加载（若有新动作帧）
新 sheet 放 `assets/`，在 `Player` 构造里 `loadAndSliceSkillSheet("assets/hero_skillN_sheet.png", layout)`，它内部已调 `normalizeFramesBottomCenter` 统一等比缩放+底部基线对齐。详见 [asset-pipeline.md](asset-pipeline.md)。

## 4. 音效（若有新声）
往 `SoundManager.createSoundCache()` 加一条预合成 8-bit PCM，配节流间隔；播放 `SoundManager.playSound("name")`。**绝不为每个音 new 线程**。

## 5. 现成常量（核对用）
- 射程：SKILL1=180 / SKILL2=240 / SKILL3=380 / SKILL4=300 / SKILL5=380 / DODGE=280。
- 冷却（帧）：`SKILL2_CD_MAX=240`(4s) / `SKILL3_CD_MAX=600`(10s) / `SKILL4_CD_MAX=360`(6s) / `SKILL5_CD_MAX=360`(6s)。SKILL1/SKILL6 无独立 CD；SKILL7 走资源门槛。
- 资源：`MAX_QI=100`、`MAX_SWORD_INTENT=100`。命中回内力示例 J 每段 +15、剑意 +10/12/18。
- 输入缓冲码（`bufferedAction`）：1-5 技能、6/7 闪身左/右、8=技能6(H)、9=技能7(O)。新技能要支持缓冲取消则在 `updateInputBuffer` 与 `tryCancelIntoSkill` 补码与分支。

## 6. 常见坑（必看）
- **取消窗口由 `TIMELINES.get(lastSkillState)` 决定**，`transitionToRecover(frames, cancelFrames)` 的第二参数当前**未被 RECOVER 读取**（`currentCancelWindowFrames` 是死字段）。要让新技能可被取消接续，靠它的 `SkillTimeline.cancelWindowFrames` + 在 `tryCancelIntoSkill` 里按 `lastSkillState` 加分支。
- 多段技能切帧的时间桶要对齐真实命中帧，否则“劈下去”和“判定生效”错位、读感软。
- 加了 `case SKILLN` 别忘了同步所有 `switch(state)`（grep `case SKILL`）。
- 改完 `mvn clean compile` + `mvn exec:java` 实机验收（见 SKILL.md 末尾检查问题）。
