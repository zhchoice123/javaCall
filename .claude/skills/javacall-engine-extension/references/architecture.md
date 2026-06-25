# 引擎架构（子系统与确切代码位置）

> 行号会漂，用 grep 找符号。9 个源文件约 5000+ 行，纯逻辑的 `World`/`SkillTimeline` 与战斗数值可跨平台复用，绑死桌面的是渲染/输入/音频。

## 游戏循环（GamePanel）
- 实现 `Runnable`，60fps 定帧，nanosecond delta 累加器，单帧最多 5 次追帧防死亡螺旋。
- `update()` 开头处理 `hitStopFrames`（冻结）与 `slowMoFrames`（半速：间帧跳过实体更新，渲染/粒子照常）。命中高潮调 `triggerHitStop`/`triggerSlowMo`。
- 两条线程碰游戏状态：**循环线程**（update）与 **Swing EDT**（paintComponent）。GamePanel 给 EDT 发布稳定的粒子渲染快照；`spawnParticle` 在粒子压缩遍历期间(`sweepingParticles`)或 EDT 调用时转入 `pendingParticles`，遍历后合并——**任何“粒子里再生成粒子”都要走 `spawnParticle`，不要直接塞列表**。
- `paintComponent`：震屏偏移 + hit-stop 微抖 → 背景 → 地面 → 暗场 dim mask（SKILL3/SKILL7 连击期压暗）→ 接地投影 `drawGroundShadow` → `dummy.draw` → `player.draw` → 粒子 → 全屏白闪 → 还原偏移 → `drawHUD`。

## World 服务接口（解耦实体与中枢）
实体只依赖 `World`，不直接依赖 GamePanel。方法：`spawnParticle / triggerScreenShake / triggerHitStop / triggerSlowMo / triggerFlash / addCombo / resetCombo / getComboCount / addDamage / pushLeavesRadial / isDebugVisible / triggerTranscendBurst`。
**加新全局效果**＝在 `World` 加方法 + 在 `GamePanel` 实现（`triggerSlowMo` 就是这么加的范本）。

## Player（玩家实体）
- 帧计数状态机：`IDLE, RUN, SKILL1..SKILL7, DODGE, RECOVER`；核心计数器 `attackTimer`。
- 资源：`qi`（内力，`MAX_QI=100`）、`swordIntent`（剑意，`MAX_SWORD_INTENT=100`）。
- 输入：`keySkill1..7 / keyDodgeLeft/Right / keyLeft/Right/Jump`；`updateInputBuffer()` 提供 10 帧缓冲（`bufferedAction` 码 1-5 技能 / 6,7 闪身 / 8=H / 9=O），硬直中预输入、可行动时自动释放。
- 物理：`GRAVITY=0.6`、`JUMP_FORCE=-14`、`WALK_SPEED`；重力跳跃。
- 技能：`trySkillN`（校验+起手）→ `startSkill` → 状态机推进（时间线或自定义）→ `performSkillN`/命中分支结算 → `transitionToRecover` 收招。
- 投射物范本（御剑诀）：`spawnRainSword` 发视觉粒子 + 登记 `rainSwordLandTimer/X/Y/Damage` 槽；`updateRainSwordStrikes` 在落点帧结算伤害。**粒子只表现**。
- 动画：`getActiveSkillFrame` 按状态+`attackTimer` 选帧；`shadowHistory`（残影，`synchronized` 守护）；`updateSwordTip` 剑尖拖尾。
- 连招：`recordHit(tag)` 入 `hitHistory`；`isComboChapterActive(章)` 映射 起=J1/J2/J3、承=H、转=K/I/U/K_PARRY、合=L/O；套路识别 `checkComboRoutinesOnCast`。

## Dummy（木桩敌人）
- 反击循环：`counterAttackCooldown` → `warningTimer`(红圈+“危!”+warning 音) → `strikeTimer`(第8帧判定横扫)。应对：起跳 / 无敌帧(闪身/SKILL3) / SKILL2 前15帧完美招架（木桩气绝150帧、受伤×2、反弹）。
- `takeDamage(amount)`：眩晕期 ×2；摆幅 `shakeTime` 随伤害分级（表现“重击份量”）；HP 0 → `respawnTimer` 复活。
- 档位：`setMode(1/2/3)` = 演武/铁桩/静桩（HP、反击冷却、警告时长不同）。
- **`applyKnockback` 是空操作**（用户要求木桩固定不位移）；`getCenterX()` 含 knockback 位移但实际恒为 0。

## SkillTimeline
`new SkillTimeline(endFrame, recoveryFrames, cancelWindowFrames)` + `addEvent(frame, "hit")`，存入 `Player.TIMELINES`（EnumMap）。SKILL1=(20,15,8) hit@7；SKILL2=(50,18,10) hit@16。
RECOVER 取消窗口读 `TIMELINES.get(lastSkillState).cancelWindowFrames`（见 contracts-and-gotchas 的死字段坑）。

## Particle（统一特效）
单类 + `enum Type`(WOOD_CHIP/SPARK/TEXT/SLASH_ARC/DUST/TAIJI_SYMBOL/RAIN_SWORD/SLASH_LINE/LEAF/INK_*/GROUND_CRACK/DARK_AURA/WHITE_SHADOW) + 工厂方法（`createSpark/createDamageText/createSpecialText/createRainSword/createWoodChip/createLeaf...`）。`update(dummy, gp)` 返回 false 即移除；`draw(g2d)` 按 type 画。受 `MAX_PARTICLES=220` 上限。
**契约**：粒子不结算伤害；要连锁生成走 `gp.spawnParticle`。

## ImageUtils（素材管线）
- `loadAndCleanImage(path[, drawW, drawH])`：ImageIO 读 + 边缘泛洪去白/灰底（`removeCheckerboardBackground`）+ 可选预缩放（取绘制尺寸 2× 兼顾 Retina）。
- `normalizeFramesBottomCenter(frames, boxW, boxH)`：一组紧贴裁剪帧 → 统一等比缩放（同图集共用一个系数，保帧间相对大小）+ 水平居中 + 底部基线对齐。**消除帧间忽大忽小/上下跳**。
- 切帧 `loadAndSliceSkillSheet(path, layout)`（layout 0/1/3/4 对应不同网格）→ 末尾统一 normalize。
- **UI 素材注意**：带真 alpha 的 UI 图不能走 `removeCheckerboardBackground`（会误抠浅色纸纹），需另走保 alpha 的加载路径。

## SoundManager（音效）
静态 `createSoundCache()` 预合成各类型 8-bit PCM 字节缓冲；`playSound(type)` 提交到有界线程池（2 线程/队列8/丢弃策略）+ 按类型节流；每音频线程复用一个 `SourceDataLine`。现有：slash/parry/stun/hit/omni/qi_empty/parry_boom/ready/warning。**加新音进缓存，别 new 线程**。

## 屏幕特效（GamePanel）
`triggerScreenShake(frames)`（强度随时长）、`triggerHitStop(frames)`（`Math.max` 取值，冻结实体+连击计时，渲染/粒子/闪光照常）、`triggerSlowMo(frames)`（半速）、`triggerFlash(alpha)`（全屏白闪递减）。
连击里程碑仪式在 `GamePanel.addCombo`（15 觉醒、30 天人合一，门闩防重复）。
