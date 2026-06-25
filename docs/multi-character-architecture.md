# 多角色架构 · 数据驱动 moveset 抽取方案与当前接入记录

> 分支 `feature/multi-character-engine`。目标：把"招式"从 `Player` 里抽出来，让
> **角色 = 一套 moveset + 一套精灵 + 一套资源规则**，使"加角色/改武功"从"改十几处硬编码"变成"填一张表"。
> 承接 `docs/engine-extraction-analysis.md` 的抽取规划；新角色美术见 `docs/character2-daoke-design-and-art-prompts.md`（由 antigravity 出图）。
> 原则（沿用既有约束）：**先抽小组件、行为保持、逐步实机回归，禁止 big-bang**。

## 零、当前代码接入记录（2026-06-14）

当前最新代码已经接入第二可操作角色 **`孤刀·裴渊`**，角色切换键为 `C`。这份文档不再只是方案文档：`Fighter` / `Moveset` / `Skill` / `SpriteSet` / `ResourceModel` / `SkillEffect` 已经存在，并在 `Player` 构造阶段组装 `墨衣剑客` 与 `孤刀·裴渊` 两套角色数据。

### 已经落地的抽象

| 文件 | 当前职责 |
|---|---|
| `src/Fighter.java` | 一个可操作角色：`id/name/width/height` + `SpriteSet` + `Moveset`。实际命名为 `Fighter`，避免遮蔽 `java.lang.Character`。 |
| `src/Moveset.java` | 保存角色招式列表、资源模型、觉醒阈值，并提供 `byKey` / `byId` / `chapterForTag` 查询。 |
| `src/Skill.java` | 单招数据：键位、章法、消耗、冷却、范围、sheetKey、timeline、effect，以及运行时 `cd/readyFlash`。 |
| `src/SpriteSet.java` | 保存角色基准图、跑动帧、白色残影帧、技能帧 `skillFrames`。 |
| `src/ResourceModel.java` | 声明角色资源类型：剑客为 `内力 + 剑意`，刀客为 `怒气`。 |
| `src/SkillEffect.java` | 技能命中结算钩子，供 timeline 驱动的招式调用。 |

### 当前两个角色配置

| 角色 | `id` | 体型 | 资源 | 当前技能 |
|---|---|---:|---|---|
| 墨衣剑客 | `swordsman` | 120×120 | 内力、剑意 | `J` 三叠浪、`K` 太极阵、`L` 飞影斩、`I` 墨影瞬、`U` 御剑诀、`H` 踏雪步、`O` 归宗奥、`P` 剑罡崩 |
| 孤刀·裴渊 | `saber` | 140×140 | 怒气 | `J` 劈山斩、`H` 碾步、`K` 铁山式、`I` 崩刀、`U` 拔刀·一闪、`O` 裂地斩 |

刀客无 `L` 键技能；`P` 目前是剑客的新增技能。`C` 只在 `IDLE/RUN` 状态下切换角色，切换时重置 DPS 统计，并通过飘字提示当前角色。

### 刀客素材接入

`buildSaberFighter()` 当前加载以下素材：

| sheetKey | 文件 | 布局 |
|---|---|---|
| `base` | `assets/hero2_base.png` | 单帧 |
| `run` | `assets/hero2_run_sheet.png` | 2×3 跑动帧 |
| `pishan` | `assets/hero2_skill_pishan_sheet.png` | 3×3 |
| `bengdao` | `assets/hero2_skill_bengdao_sheet.png` | 1×3 |
| `battou` | `assets/hero2_skill_battou_sheet.png` | 2×3 |
| `liedi` | `assets/hero2_skill_liedi_sheet.png` | 2×3 |
| `nianbu` | `assets/hero2_skill_nianbu_sheet.png` | 1×3 |
| `tieshan` | `assets/hero2_skill_tieshan_sheet.png` | 2×2，当前取 0/1/3 三帧 |

当前 `switchToSaber()` 已经把 `skill1ChainFrames/skill2Frames/skill4Frames/skill5Frames/skill6Frames/skill7Frames` 分别指向刀客的 `pishan/tieshan/bengdao/battou/nianbu/liedi`。`skill3Frames` 对刀客置空，因为刀客没有 `L` 技能。

### 已经数据驱动的部分

- HUD 槽位数量、键位、技能名、冷却、readyFlash 已经按 `player.moveset.skills` 遍历。
- HUD 资源条已经按角色区分：剑客绘制内力/剑意，刀客绘制怒气与 `[狂战]`。
- 章法查询已经可以通过 `Moveset.chapterForTag()` 从技能 tags 反查 `起/承/转/合`。
- 第二角色的技能列表、资源模型、体型和素材集合已经集中在 `buildSaberFighter()`。
- `K/P/I` 等部分招式已经通过 `Skill.timeline` + `activeSkill.effect` 进入通用结算路径。

### 仍然没有完全抽干的部分

- `Player.State` 仍保留 `SKILL1..SKILL8`，还不是单一 `CASTING` 状态。
- `trySkillN`、`update()` 主 switch、`getActiveSkillFrame()` 仍按技能编号和 `fighter.id` 分支；新增角色时仍可能需要改 `Player`。
- `GamePanel` 输入仍是 `keySkill1..keySkill8` 布尔字段映射，尚未完全改成 `moveset.byKey()` 派发。
- `ResourceModel` 目前主要是声明数据；实际扣除、回复、闪烁仍落在 `qi/swordIntent/rage` 这些 `Player` 字段与分支逻辑里。
- 切换入口目前只有 `C` 键，没有选人界面、角色预览、角色锁定或开局选择。
- 刀客 `tieshan` 当前代码按 2×2 布局取三帧；如果后续美术改回 1×3，需要同步调整 `loadAndSliceSkillSheet` 的 layout 参数。

## 一、迁移前问题：moveset 曾焊死在 Player + GamePanel

一个"角色"现在 = 散落硬编码：`State` 枚举的 `SKILL1..8`、每招的 `trySkillN`/`performSkillN`、
update 主 switch 的 `case SKILLn`、`getActiveSkillFrame` 的逐 case、构造里逐张 load 的 `skillNFrames`、
GamePanel 的 `VK_x→keySkillN` 与 HUD `i==n→key/name/cd`、`recordHit`+`isComboChapterActive` 的 tag→章法、
写死的 `qi/swordIntent` 两字段与两条 HUD 条。加第二个角色＝把每处再分支一遍 → 必乱。

## 二、目标抽象（Java 8 友好，不过度设计）

```java
interface SkillEffect { void perform(Player p, Dummy d, World w, boolean awakened); }

class Skill {                 // 一招 = 数据 + 效果钩子（取代 trySkillN/performSkillN 对）
    String id, name;          // "P","剑罡崩"
    int key;                  // KeyEvent.VK_P
    String chapter;           // 起/承/转/合
    int qiCost, intentCost, cdMax;   // 资源由 ResourceModel 解释
    double range; boolean requireFacing;
    SkillTimeline timeline;   // 复用现有类
    String sheetKey;          // 取哪张帧图 + 选帧规则
    SkillEffect effect;       // 命中结算
    // 运行时：int cd, readyFlash;
}

class ResourceModel { ... }   // 角色声明若干资源（剑客=内力+剑意；刀客=怒气）
class Moveset { List<Skill> skills; ResourceModel resources; /*章法映射、觉醒阈值*/ }
class SpriteSet { BufferedImage[] run, idle; Map<String,BufferedImage[]> skillFrames; }
class Fighter { String id, name; SpriteSet sprites; Moveset moveset; int width, height; }
```

`Player` 退化为**通用载体**：持 `Fighter current` + 运行时状态（资源值、attackTimer、状态机）。
状态机从 `case SKILL1..8` 简化为通用 `CASTING`：推进 `activeSkill.timeline`，遇 `"hit"` 调 `activeSkill.effect.perform`，到 endFrame 收招。GamePanel 的输入/HUD **遍历 `current.moveset.skills`** 取 key/name/cd。

## 三、迁移顺序与当前状态（每步实机回归 `captures/`，行为不得变）

1. **抽 `Skill`，行为零变化**：已部分完成。现有剑客与刀客都注册为 `Moveset`；但不少招式仍在旧 `trySkillN`/`performSkillN` 路径里。
2. **输入 + HUD 遍历 moveset**：HUD 已基本完成；输入尚未完成，`GamePanel` 仍通过 `keySkillN` 触发。
3. **状态机通用化**：未完成。`case SKILL1..8` 仍是主要状态机，只有部分 timeline 招式通过 `activeSkill.effect` 收敛。
4. **加角色二 = 纯数据**：已接入角色二，但还不是纯数据新增；刀客仍在 `Player` 里有专门分支。下一步目标是把这些分支继续下沉到 `Skill`/`Moveset`/选帧策略里。

## 四、落点对照（抽完后读哪）

| 现在（硬编码） | 抽象后（数据驱动） |
|---|---|
| `keySkillN` + keyPressed 映射 | `skill.key` 遍历绑定 |
| `trySkillN`/`performSkillN` | `Skill.tryCast()` / `skill.effect.perform()` |
| `case SKILLn`（update/选帧） | `advanceActiveSkill()` / `activeSkill.frameAt(t)` |
| `skillNFrames` 字段 | `SpriteSet.skillFrames[sheetKey]` |
| HUD `i==n→…` | `for skill in moveset` 读 key/name/cd |
| `recordHit("K")` + 章法 | `skill.chapter` |
| `qi`/`swordIntent` + 两条 HUD | `ResourceModel`（角色声明 N 条资源） |

## 五、注意

- 受击硬直不可取消的安全性（`enterHitstun` 置 `lastSkillState=IDLE`）必须保留。
- HUD 视觉风格统一/角色描边等**美术件由 antigravity 出**（见 [[art-delegated-to-antigravity]] 工作约定）；本分支代码侧只提供数据驱动 hook，不投入视觉绘制。
- 性能/线程约束不变（static final 渲染对象、加载期预缩放、synchronized 共享集合、无 Thread.sleep）。
