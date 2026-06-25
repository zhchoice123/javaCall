# 工程契约 + 本项目反直觉的坑

## 硬契约（违反会破坏性能/线程/手感）
1. **`package src;`**，源码在 `src/`，`pom.xml` 的 sourceDirectory = `src`。
2. **帧驱动**：60 帧=1 秒，所有时间用帧。
3. **不阻塞循环**：update/技能/命中里**没有 `Thread.sleep`**。停顿=`triggerHitStop`，慢放=`triggerSlowMo`。游戏循环末尾那个 sleep 是**帧节拍器**，别误删也别在别处仿造。
4. **粒子纯视觉**：伤害由实体帧时间线结算；粒子内连锁生成走 `gp.spawnParticle`（有 `sweepingParticles` 安全闸）。
5. **多段=帧时间线**，不是循环+sleep。
6. **渲染对象 `static final`**：每帧复用的 Font/Color/BasicStroke 必须静态常量；HUD 文本“值变才重建”；素材加载期预缩放，热路径只小图 blit。
7. **跨线程集合双侧 `synchronized`**：循环线程(update) vs EDT(paint)。范本 `shadowHistory`、粒子快照/`pendingParticles`。
8. **改完编译+实机**：`mvn clean compile` && `mvn exec:java`（项目根目录）；手感/视觉看截图，不靠读码下结论。

继承自 `docs/interaction-optimization-plan.md`（两轮性能优化的强制规则）。

## 反直觉的坑（踩过，省后人时间）

### 1. 木桩 `applyKnockback` 是空操作
`Dummy.applyKnockback` 里 `knockbackVx = 0` 直接返回——**用户明确要求木桩固定不位移**。所以：
- 别试图“加击退让木桩滑动”。
- “重击份量”靠 `Dummy.takeDamage` 的摆幅 `shakeTime`（已随伤害分级）+ 木屑碎屑 + hit-stop 表现。
- `getCenterX()` 含 `knockbackX` 但其值恒为 0。

### 2. `currentCancelWindowFrames` / `currentRecoveryFrames` 是死字段
`transitionToRecover(recoveryFrames, cancelWindowFrames)` 会存这俩字段，但 **RECOVER 状态的取消判定根本不读它们**——实际读的是 `TIMELINES.get(lastSkillState).cancelWindowFrames` 与 `.recoveryFrames`。
后果：给 `transitionToRecover` 传的第二参数**不生效**。要让某技能在收招期可被取消接续，必须：
- 给它的 `SkillTimeline` 设 `cancelWindowFrames`，且
- 在 `Player.tryCancelIntoSkill` 里按 `lastSkillState` 加“可取消进哪些技能”的分支。
（要不要把死字段真正接通是一项有意识的改造，涉及受击硬直安全性——`enterHitstun` 故意把 `lastSkillState=IDLE` 使受击不可取消，改动时别破坏这点。）

### 3. 受击硬直必须不可取消
`enterHitstun` 设 `lastSkillState=State.IDLE`（无时间线）→ RECOVER 取消逻辑查不到窗口 → 受击硬直全程不可取消。**这是木桩反击有效的前提**。任何“后摇可取消/可位移脱离”的改动都要用 `lastSkillState != State.IDLE` 把受击硬直排除在外（C2 后摇位移取消就是这么做的）。

### 4. 本机中文输入法会抢键，破坏实机截图测试
用 computer-use 驱动游戏时，系统中文输入法会把字母键（J/K/L/I/U/H/O/A/D）吞进候选框，导致按键到不了 KeyListener。测试前先切英文输入法（如 ctrl+space），且每次重新聚焦窗口后可能要再切。窗口也可能被误拖动。截图测试不稳时优先怀疑这个，而非代码。

### 5. UI 素材不能走人物图的去白底
`removeCheckerboardBackground` 是边缘泛洪去白/灰，对“白底人物 sheet”对，但会**误抠掉浅色纸纹的 UI 边框**。UI 真 alpha 素材要另走保 alpha 的加载路径（见 `docs/visual-style-guide-and-art-spec.md` 第四节）。

### 6. 飘字会叠成糊——走节流入口
招式名用 `Player.spawnCastLabel(...)`（18 帧节流），失败提示用 `rejectSkillCast`/`showHint`（去重节流）。**别裸 `Particle.createSpecialText` 到玩家头顶 y-45**，连点会重影成一团。

### 7. 加 `case SKILLn` 要同步所有 switch
新状态/新技能至少涉及：update 主 switch、`getActiveSkillFrame`（选帧）、`drawHUD` 状态文案、`getSwordAngleForState`、HUD 槽位循环。grep `case SKILL` 找全，漏一个就出现“某状态下不绘制/不选帧”。
