# 武功规格表模板（动手写码前填满）

> 先填这张表，对齐 `docs/content-expansion-and-ux-plan.md` 的帧数据与内力/剑意经济，再按
> `references/add-skill-recipe.md` 接线。**先定它在战斗流程里的位置，再定伤害数字。**

```
名称（中文武功名）：
按键：
状态槽：SKILL?（复用现有还是新增 SKILL8）
章法定位：起 / 承 / 转 / 合      （起=低成本起手建资源；承=衔接位移；转=控场突进变招；合=终结爆发）
recordHit 标记 + 章法映射：       （在 isComboChapterActive 对应章节加此标记）

— 资源与门槛 —
内力消耗：            （MAX_QI=100）
剑意消耗/产出：        （MAX_SWORD_INTENT=100；命中回多少剑意）
冷却（帧）：           （60帧=1秒；无独立CD则写“无，靠节奏/资源限频”）
觉醒/特殊门槛：        （如奥义需 swordIntent==100 且 combo>=15）

— 距离与位移 —
释放射程：            （现有 180/240/300/380 可参照）
是否需面向目标：
自身位移：            （突进/后撤/无）
对敌效果：            （木桩固定不位移；用 takeDamage 摆幅表现份量）

— 时间线（帧）—
实现路径：A 时间线 / B 自定义 switch
起势帧 → 命中帧 → 结束帧 → 恢复帧 → 取消窗口帧
多段：每段间隔帧 / 段数 / 各段命中帧
（A 路径：SkillTimeline(end, recovery, cancel) + addEvent(hit,"hit")）

— 帧图 —
sheet 文件名：assets/hero_____sheet.png
网格 layout：           （0=1×3 / 1,2=2×2 / 3=3×3 / 4=2×3上半）
预备/命中/收势 各对应第几格：

— 伤害 —
基础伤害（普通/觉醒×1.5）：
多段：每段伤害 / 总伤害：
剑意“蓄势”增益（≥50 时）：

— 反馈 —
命中：triggerHitEffects（已分级 hit-stop/震屏/木屑/摆幅/飘字）是否够用？另加：
hit-stop 帧 / slow-mo 帧 / 震屏帧：
粒子（复用哪个 Type / 是否新增）：
音效（复用 slash/omni... / 是否进 createSoundCache 新增）：
招式名飘字：spawnCastLabel(offsetX, aboveY, "名!", color)

— 失败提示 —
冷却中 / 内力不足 / 剑意不足 / 距离太远：（走 rejectSkillCast / showHint，勿裸 spawn）

— 验收关键帧 —
要截图/录屏观察的帧与判断点：（命中帧与判定帧是否一致？人物完整不丢头/脚/剑尖？粒子是否遮挡？输入只触发一次？F3 loop ms 是否平稳？）
```
