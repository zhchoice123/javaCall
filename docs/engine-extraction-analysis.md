# javaCall 项目架构分析与引擎化提取方案

> 本文基于对 9 个核心源文件、约 5000+ 行代码的全面阅读，从优点、缺点、可引擎化提取部分、落地路线及后续扩展方向五个维度给出系统性分析。
> 目标：将项目中与具体玩法解耦的通用能力提取为可复用的 2D 动作游戏引擎，支撑后续多角色、多敌人、多技能的内容扩展。

---

## 一、项目优点（值得保留的设计）

| 维度 | 具体优点 |
|------|---------|
| **渲染性能意识强** | 大量使用 `static final` 缓存 Font/Color/Stroke；背景图预缩放+烘焙遮罩；HUD 字符串仅在数值变化时重建，避免每帧 GC。 |
| **并发安全设计** | 粒子系统采用 `updateList` + `renderSnapshot` 双缓冲，配合 `pendingParticles` 队列处理跨线程生成；`shadowHistory` 使用 `synchronized` 保护。 |
| **帧驱动时间系统** | 全部逻辑基于帧计数器（60fps = 1秒），配合 nanosecond delta 累加器和最大 5 帧追帧保护，避免死亡螺旋。 |
| **非阻塞演出系统** | `hitStop`（命中停顿）和 `slowMo`（慢放）通过跳过实体更新帧实现，不阻塞游戏循环；粒子、震屏、闪光照常渲染。 |
| **输入缓冲** | 10 帧输入缓冲窗口，让玩家在硬直中提前按键，回到可行动态时自动释放，提升格斗手感。 |
| **技能时间线抽象** | `SkillTimeline` 将打击帧/结束帧/收招硬直/取消窗口集中管理，`SKILL2` 已实现纯时间线驱动。 |
| **残影与拖尾系统** | `ShadowFrame` 残影结构完整（位置、倾斜、缩放、武器角度、透明度），剑尖拖尾通过纯数学计算世界坐标生成，不依赖 Graphics2D。 |
| **音效架构成熟** | `SoundManager` 预生成 PCM 缓存 + 线程池限流（2线程/8队列）+ 按类型节流，播放零延迟。 |
| **图像工具链完整** | `ImageUtils` 的 border-seed flood fill 去背景、统一颜色（水墨灰度+保留肤色/青玉）、底部基线对齐的 `normalizeFramesBottomCenter`，已形成管线。 |
| **World 接口解耦** | 实体通过 `World` 接口申请粒子/震屏/连击等服务，不直接依赖 `GamePanel` 内部。 |

---

## 二、项目缺点（制约扩展的核心瓶颈）

### 1. God Class 泛滥（最严重的架构债）
- **`Player.java`（2758 行）**：同时承载了状态机、输入响应、7个技能的完整逻辑、资源管理（内力/剑意）、冷却系统、碰撞判定、动画帧选择、残影系统、剑尖物理追踪、角色绘制（含分腿跑动算法）、武器绘制。
- **`GamePanel.java`（1146 行）**：同时是 `JPanel`（渲染）、`Runnable`（主循环）、`KeyListener`（输入）、`World`（服务枢纽），并内嵌了全部 HUD 绘制（操作说明、连击数、境界、技能栏、资源条、印章指示器、调试面板）。

### 2. 技能系统完全硬编码
- 所有技能数据（伤害、范围、消耗、冷却、帧事件、取消路由）散布在 `Player` 的常量和方法中。
- `State` 枚举直接列出 `SKILL1`~`SKILL7`，每加一个技能就要改枚举、`switch(state)`、增加 `trySkillX` 方法、`keySkillX` 字段、`skillXCD` 字段、`skillXFrames` 数组、`getActiveSkillFrame` 逻辑、HUD 绘制代码。
- **取消路由** 写在 `tryCancelIntoSkill` 的巨型 if-else 中，是写死的邻接表。

### 3. 绘制与逻辑强耦合
- `Player.draw()` 和 `Dummy.draw()` 直接接收 `Graphics2D` 进行绘制，包含大量精灵图选择、形变、武器绘制逻辑。
- `GamePanel.paintComponent()` 硬编码了所有 UI 布局坐标和样式，新增一个资源类型或技能栏位需要修改多处。

### 4. 缺乏通用实体框架
- 没有 `Entity` 基类，`Player` 和 `Dummy` 各自重复定义 `x, y, width, height, vx, vy, facingRight`。
- 没有通用的动画/精灵组件，每个技能的图集加载、切分、帧选择逻辑都写在 `Player` 的私有方法中。

### 5. 包结构扁平
- 所有类都在 `package src;` 下，没有 `engine`、`entity`、`skill`、`render`、`input` 等分层，随着内容增加会迅速失控。

### 6. 受击/攻击系统未抽象
- `Dummy` 的反击、预警、眩晕、击碎逻辑与木桩强绑定。
- 没有通用的 `Hitbox` / `Hurtbox` / `DamageEvent` 机制，`Player` 直接 `new Rectangle(...)` 做交集判定。

### 7. 输入映射硬编码
- `keyPressed` 中是长达 80+ 行的 if-else 链，直接映射 `VK_J` → `player.keySkill1 = true`，无法支持改键、手柄或 AI 输入。

### 8. 测试性极差
- `Player` 依赖 `World` 和 `Dummy`，但状态机与输入标志位、技能尝试逻辑完全缠绕，无法单独实例化一个角色测试某套技能连招。

---

## 三、可抽取为引擎/框架的部分

以下是按 **抽取优先级** 和 **复用价值** 排序的模块，以及抽取后的预期形态。

### 第一层：立即可抽取（低风险、零侵入）

| 模块 | 当前形态 | 抽取为引擎组件 |
|------|---------|---------------|
| **ImageUtils** | 静态工具类 | `engine.util.ImageUtils` — 去背景、颜色统一、帧规整、硬件兼容缩放 |
| **SoundManager** | 静态工具类 | `engine.audio.AudioManager` — 缓存 + 线程池 + 节流播放；支持外部文件加载而非仅程序化生成 |
| **ParticleSystem** | `GamePanel` 内嵌管理 + `Particle` 数据类 | `engine.vfx.ParticleSystem`（上限管理、双缓冲、类型注册、风压接口）+ `engine.vfx.Particle`（数据定义） |
| **ScreenEffects** | `GamePanel` 内字段 + `World` 接口方法 | `engine.render.PostEffectManager` — ScreenShake、Flash、HitStop、SlowMo 作为独立后处理管线 |

### 第二层：中等重构（需要拆分现有类）

| 模块 | 抽取方案 |
|------|---------|
| **GameLoop** | 从 `GamePanel` 中抽出 `engine.core.GameLoop`（固定步长 + delta + 追帧保护），`GamePanel` 只负责渲染和 Swing 桥接。 |
| **World / Scene** | 将 `World` 扩展为 `engine.scene.Scene`：管理实体列表、粒子系统、后效、摄像机；实体只持有 `Scene` 引用。 |
| **Entity 基类** | 抽取 `engine.entity.Entity`：统一位置、速度、尺寸、朝向、存活状态；`Player` / `Dummy` / 未来敌人全部继承。 |
| **StateMachine** | 抽取 `engine.ai.StateMachine<S>`：支持 `onEnter` / `onUpdate` / `onExit` / `canTransitionTo`，让 `Player` 的巨型 switch 变成注册式状态机。 |
| **InputBuffer & ActionMapper** | 抽取 `engine.input.InputSystem`：将物理按键映射为抽象 Action（`JUMP`、`SKILL_1`、`DODGE_LEFT`），再输出给实体；支持 10 帧缓冲和 AI/录像回放注入。 |

### 第三层：深度重构（为"新角色、新技能、新敌人"铺路）

这是最能释放扩展性的部分，也是后续内容复用的核心。

#### 3.1 技能系统（Skill System）→ `engine.skill.*`

**现状问题**：`Player` 里每个技能都是手写代码。

**抽取目标**：
- **`SkillDefinition`**：数据对象，包含：
  - 消耗（内力/剑意/其他资源）
  - 冷却帧数
  - 释放距离、是否需要面向目标
  - `SkillTimeline`（打击帧、结束帧、收招帧、取消窗口）
  - 取消路由表（`cancelRoutes: Map<State, List<State>>`）
- **`SkillExecutor`**：运行时实例，按时间线推进，在特定帧触发事件（`ON_HIT`、`ON_MOVE`、`ON_SPAWN_VFX`、`ON_TELEPORT`）。
- **`SkillRegistry`**：按角色或职业注册可用技能，新角色只需配置 JSON/Map，无需修改状态机枚举。

**收益**：新增一个角色（如"拳师"、"枪客"）时，只需配置技能数据和时间线，不用新增 `State.SKILL8`。

#### 3.2 动画/精灵系统（Sprite System）→ `engine.render.sprite.*`

**现状问题**：`Player` 里每个动作都有自己的 `BufferedImage[]` 和选择逻辑。

**抽取目标**：
- **`SpriteSheet`**：统一封装图集加载、切分、底部基线对齐。
- **`Animator`**：组件化，根据当前 `State` + `timer` 自动查询对应帧，支持：
  - 循环动画（RUN、IDLE）
  - 单次动画（SKILL，播完进入收招）
  - 子动画索引（如 SKILL3 的 `skill3ActionType`）
- **`RenderComponent`**：负责绘制本体和残影，实体不再直接持有 `draw(Graphics2D)`。

**收益**：任何实体（玩家、敌人、NPC）只要挂载 `Animator` 并指定图集，就能自动播放动作。

#### 3.3 战斗框架（Combat Framework）→ `engine.combat.*`

**现状问题**：碰撞、伤害、受击、击退、眩晕全部写死在 `Player` 和 `Dummy` 中。

**抽取目标**：
- **`Hitbox` / `Hurtbox`**：挂载在实体上的矩形碰撞组件，支持帧驱动开关（只在特定攻击帧生效）。
- **`DamageEvent`**：包含来源、目标、伤害值、类型、是否暴击、击退力。
- **`CombatSystem`**：统一处理 `Hitbox-Hurtbox` 交集 → 生成 `DamageEvent` → 应用伤害 → 触发受击反应（击退/眩晕/硬直）。
- **`ReactionState`**：通用的受击状态（`HITSTUN`、`KNOCKBACK`、`STUN`、`DEAD`），替代 `Dummy` 里写死的反击逻辑。

**收益**：未来加入第二个敌人（如"铁甲卫"），只需配置它的 `Hurtbox` 和受击反应参数，无需复制 `Dummy` 的代码。

#### 3.4 连招/套路检测器（Combo System）→ `engine.combo.*`

**现状问题**：`checkComboRoutinesOnCast` 和 `isComboChapterActive` 硬编码了"三才剑诀"、"影杀剑诀"、"归宗剑诀"的判定。

**抽取目标**：
- **`ComboRoutine`**：数据定义，包含：
  - 招式序列模式（如 `["J1","J2","J3","K","L"]`）
  - 帧间隔约束（每步最大间隔帧数）
  - 触发奖励（伤害加成、特效、额外段数）
- **`ComboDetector`**：监听 `HitRecord` 历史，自动匹配所有已注册套路。
- **`ComboCounter`**：独立管理连击数、连击计时、觉醒阈值、境界评级。

**收益**：设计师只需在配置中新增一套连招套路，无需修改代码。

---

## 四、后续落地路线图建议

如果目标是"抽一部分当引擎，给其他角色和内容扩展使用"，建议分三步走：

### 阶段一：地基（1-2 周）
1. **目录重构**：建立 `engine` / `game` 分层，把 `ImageUtils`、`SoundManager`、`ParticleSystem`、`ScreenEffects` 移入 `engine`。
2. **提取 GameLoop**：`GamePanel` 瘦身，只保留 Swing 相关的 `paintComponent` 和键盘监听桥接。
3. **引入 Entity 基类**：让 `Player` 和 `Dummy` 继承统一实体，把位置/速度/朝向上浮。

### 阶段二：格斗引擎核心（2-3 周）
1. **StateMachine 通用化**：把 `Player` 的 `switch(state)` 拆成 `State` 对象（`IdleState`、`RunState`、`SkillState`）。
2. **技能配置化**：把 7 个技能的数据（伤害、范围、冷却、时间线）抽取为 `SkillDefinition`，`Player` 只保留一个 `Map<String, Skill>`。
3. **InputSystem 抽象化**：按键映射改为 Action 抽象，支持缓冲和取消。

### 阶段三：内容扩展（持续）
1. **CombatSystem + Hitbox/Hurtbox**：让攻击判定脱离 `Player` 的 `new Rectangle`。
2. **Animator 组件化**：角色绘制完全由 `Animator` 接管，`Player` 不再关心 `skillXFrames`。
3. **新角色接入**：新增一个角色 = 新增一套 `SpriteSheet` + 一组 `SkillDefinition` + 一个继承 `Entity` 的配置类，**零修改引擎代码**。

---

## 五、后续元素展开方向

以下列出引擎化完成后，各内容维度可以沿什么方向持续扩展，每个方向都尽量保持"配置驱动、零侵入引擎"的原则。

### 5.1 角色体系（Character）

| 展开方向 | 说明 |
|---------|------|
| **多角色切换** | 引擎提取后，玩家可在战斗中切换不同角色（如剑士、拳师、枪客），每个角色拥有独立的技能组、属性成长曲线、资源机制（内力/怒气/能量）。 |
| **角色差异化模板** | 引入 `CharacterArchetype` 模板：轻攻高速型、重甲慢速型、远程牵制型，分别对应不同的移动速度、受击硬直系数、格挡窗口。 |
| **AI 操控角色** | 将 `InputSystem` 抽象后，可通过 `AIController` 向角色注入虚拟输入，实现队友跟随、BOSS 战多角色协同、训练模式 AI 对手。 |
| **角色外观系统** | 基于 `SpriteSheet` + `Animator`，支持同一角色多套装束（换肤）、武器外观切换，外观与数值完全解耦。 |
| **角色成长树** | 技能不再只有固定数值，可通过配置扩展为可升级形态（如"沧海横流"可进化为"沧海四叠浪"），升级只改 `SkillDefinition` 参数。 |

### 5.2 技能体系（Skill）

| 展开方向 | 说明 |
|---------|------|
| **技能链与派生** | 当前取消路由是静态邻接表，后续可扩展为"技能树"：某些技能在命中后才解锁派生选项，派生通过 `SkillExecutor` 的动态事件触发。 |
| **蓄力与变招** | 长按技能键进入蓄力态，蓄力时间不同触发不同变招（短按横扫 / 长按纵劈），通过 `SkillTimeline` 增加蓄力阶段和分支事件实现。 |
| **环境互动技能** | 技能事件表增加 `ON_HIT_ENVIRONMENT`：击退敌人撞墙触发额外伤害、将敌人打入水面触发溺水判定，场景交互通过 `Scene` 查询实现。 |
| ** Buff / Debuff 技能** | 引入 `StatusEffect` 系统：太极化万物可给自身加"气劲"护盾，某些敌人技能可给玩家上"迟缓"或"流血"效果。 |
| **合体技 / 连携技** | 多角色在场时，满足特定招式序列可触发合体技（如 A 上挑 + B 追击），由 `ComboDetector` 扩展为多角色联合监听。 |

### 5.3 交互体系（Interaction）

| 展开方向 | 说明 |
|---------|------|
| **场景物件交互** | 木桩不仅是敌人，也可以是可破坏的场景物件（灯柱、石墩、酒坛）。引入 `Interactable` 接口，统一处理"可击打/可拾取/可触发"。 |
| **拾取与道具** | 敌人被击碎后概率掉落"剑意丹""内力丸"，玩家靠近自动拾取。道具系统通过 `Entity` 挂载 `PickupComponent` 实现。 |
| **机关与陷阱** | 场景中可配置地刺、落石、火焰喷射器等机关，机关有独立的 `StateMachine` 和触发条件（定时/玩家靠近/敌人被击退撞击）。 |
| **对话与剧情节点** | 引入 `ScriptTrigger`：进入特定区域触发对话、镜头拉近、时间冻结、演出动画，剧情脚本只驱动 `InputSystem` 和 `Camera`。 |
| **多玩家本地同屏** | `InputSystem` 支持多手柄映射，每个玩家绑定一套 Action 映射，场景管理多个 `Player` 实体，UI 分屏或共享摄像机跟随。 |

### 5.4 判定体系（Hitbox / Combat）

| 展开方向 | 说明 |
|---------|------|
| **多形状碰撞** | 当前只有矩形碰撞，后续可扩展圆形、胶囊形、扇形（用于旋风斩范围判定），`Hitbox` 组件支持形状策略替换。 |
| **格挡与弹反判定** | 引入 `Blockbox`：玩家在特定技能帧内展开格挡盒，敌人的 `Hitbox` 与 `Blockbox` 交集触发弹反（类似当前 SKILL2 的招架，但通用化）。 |
| **无敌帧与霸体** | `Entity` 增加 `InvincibilityComponent` 和 `SuperArmorComponent`：无敌帧内 `Hurtbox` 失效；霸体状态下受击不进入硬直但照常扣血。 |
| **部位破坏** | 大型敌人（如巨像）可配置多部位 `Hurtbox`（头部弱点、手臂武器、躯干护甲），不同部位受击触发不同反应和伤害倍率。 |
| **投射物系统** | 飞剑不再只是粒子，而是独立的 `ProjectileEntity`，拥有完整的 `Hitbox`、生命周期、反弹/穿透逻辑，可被格挡或闪避。 |

### 5.5 规则体系（Rule / GameMode）

| 展开方向 | 说明 |
|---------|------|
| **多模式切换** | 当前木桩三档（演武/精铁/静止）是硬编码，后续提取为 `GameMode` 配置：生存模式（限时打分）、挑战模式（限定连招通关）、无尽模式（波次敌人）。 |
| **胜负与评级** | `ComboCounter` 的评级逻辑扩展为关卡结算系统：根据时间、受击次数、最大连击、套路完成数给出 S/SS/SSS 评级。 |
| **敌人 AI 行为树** | `Dummy` 的固定反击循环扩展为 `BehaviorTree`：巡逻→警戒→追击→攻击→受击→逃跑/召唤援军，支持多种敌人类型复用同一套 AI 框架。 |
| **资源经济系统** | 战斗产出"剑心"货币，可用于解锁新角色、升级技能、购买外观。经济规则通过 `GameMode` 配置，不影响引擎核心。 |
| **成就与图鉴** | 基于 `ComboDetector` 和 `DamageEvent` 统计，自动追踪隐藏成就（如"无伤击败精铁木桩"、"单次战斗触发 3 套连招套路"）。 |

### 5.6 演出与特效体系（VFX / Camera）

| 展开方向 | 说明 |
|---------|------|
| **镜头系统** | 从 `ScreenEffects` 升级为 `Camera` 组件：支持摄像机跟随（平滑插值）、镜头缩放（大招特写）、镜头偏移（强调纵深感）。 |
| **时间扭曲** | `slowMo` 从全局扩展到局部：只有特定区域内的实体进入慢放，或仅敌人慢放而玩家正常速度，营造"子弹时间"差异感。 |
| **水墨风格滤镜** | 基于 Java2D 的后处理链：边缘勾勒（ ink outline ）、纸张纹理叠加、墨迹扩散 Shader（若未来迁移到 OpenGL）。 |
| **演出时间线** | 引入 `CinematicTimeline`：用于开场动画、BOSS 登场、必杀终结演出，可控制摄像机移动、角色强制动画、特效触发、音效同步。 |

---

## 六、总结

当前项目是一个**手感打磨非常到位、性能意识很强、演出效果丰富**的原型，但架构上仍是**以 `Player` 和 `GamePanel` 两个 God Class 为核心的单体应用**。

如果要让它成为能承载"多个角色、多种敌人、大量技能"的格斗引擎，**最优先抽取的不是某个工具类，而是"数据驱动的技能系统 + 通用的战斗框架 + 组件化的实体渲染"**。这三层一旦解耦，后续的内容扩展成本会从"改 1000 行代码"降低到"写 50 行配置"。

> **短期目标**：完成阶段一和阶段二的核心重构，使新增一个角色/技能不再需要修改 `Player.java`。
> **长期目标**：形成一套面向 2D 横版动作游戏的轻量引擎，支撑"墨影剑心"从演武场原型扩展为完整的 Roguelike 或关卡制动作游戏。
