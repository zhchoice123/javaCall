# 墨影剑心 · J 技能视觉锚点下沉问题修复记录

> 状态：P0 已实施。基于 2026-06-13 的实机运行与截图分析撰写。
> 范围：武功一 / J 键 / `SKILL1` / 「沧海横流」。
> 目标：记录 J 技能施展时人物下沉、底部被 HUD 遮挡、人物像丢失一半的问题，后续按本文档实施修复。
>
> 2026-06-13 更新：已按 P0 修复本体、残影、剑尖 / 剑气计算的 SKILL1 视觉偏移；
> 命中帧使用更大的上移量以避开当前双条 HUD（内力 + 剑意）。

---

## 一、现象记录

运行项目并触发 J 技能后，连续帧截图显示：

- 角色在施展 J 技能时会明显向下贴近底部 HUD。
- 命中帧里，人物下半身、脚部、黑色斩痕进入真气条区域。
- 画面表现像人物底部被 UI 遮住，出现“人物丢失一半”的观感。
- 收招帧有所恢复，但脚底仍然太贴近底部 HUD，缺少舞台缓冲空间。

本次验证截图目录：

```text
captures/j-skill-seq/
```

重点截图：

```text
captures/j-skill-seq/j_02.png  命中帧，遮挡最明显
captures/j-skill-seq/j_04.png  命中后仍贴近 HUD
captures/j-skill-seq/j_08.png  收招帧，仍偏低
```

P0 修复后复核截图目录：

```text
captures/j-skill-fixed/
```

重点截图：

```text
captures/j-skill-fixed/j_02.png  命中帧，人物主体已从 HUD 区域抬出
captures/j-skill-fixed/j_04.png  命中后收刀，脚底与 HUD 保留缓冲
captures/j-skill-fixed/j_08.png  收招段，未再下坠遮挡
```

---

## 二、根因定位

### 1. J 技能目标 Y 直接落在地面线

位置：`src/Player.java`

```java
dodgeTargetY = GamePanel.GROUND_Y - height;
```

J 技能突进命中时会执行：

```java
x = dodgeTargetX;
y = dodgeTargetY;
```

这会把角色逻辑脚底固定到 `GROUND_Y`。由于 HUD 紧接着地面区域绘制，技能大图底部一旦有衣摆、墨痕或斩击，就会压进 HUD。

### 2. SKILL1 渲染额外向下偏移

位置：`src/Player.java`

```java
} else if (state == State.SKILL1) {
    bobY = 5.0;
}
```

当前 `bobY = 5.0` 会让 J 技能视觉上再向下移动 5px。这个偏移与问题方向一致，会加重遮挡。

### 3. 残影仍使用向下偏移

位置：`src/Player.java`

```java
if (state == State.SKILL1) {
    sf.bobY = 5;
}
```

即使后续只修本体 `bobY`，残影仍会留在偏低位置，导致人物动作和墨影不一致。

### 4. 技能帧按底部基线对齐

位置：`src/ImageUtils.java`

```java
int dy = boxH - fh;
```

技能帧统一按图片底部贴齐。如果 J 技能帧底部包含墨痕、衣摆、剑光，而不是纯脚底，整张图片会被拉到更低的视觉锚点。表现上就是“人物脚底正常，但素材底部特效把人物拖低”。

---

## 三、修复建议

### P0：只修视觉，不改判定

不要优先改 `dodgeTargetY` 或 hitbox。J 技能命中范围和碰撞逻辑目前可用，第一步应只修渲染位置，降低改动风险。

已新增 J 技能专用视觉偏移：

```java
private static final double SKILL1_START_VISUAL_OFFSET_Y = -14.0;
private static final double SKILL1_HIT_VISUAL_OFFSET_Y = -28.0;
private static final double SKILL1_RECOVER_VISUAL_OFFSET_Y = -18.0;
```

并在 `draw()` 的 `SKILL1` 分支中使用：

```java
bobY = getSkill1VisualOffsetY(attackTimer);
```

说明：

```text
原计划建议 -10px 到 -16px；实际当前 HUD 已扩展为内力 + 剑意双条，
命中帧需要 -28px 才能稳定避开 HUD 遮挡。
```

以 `captures/j-skill-fixed/` 截图复核为准。目标是命中帧人物底部不再进入真气条区域。

### P0：同步残影偏移

残影与本体必须使用同一视觉偏移：

```java
sf.bobY = SKILL1_VISUAL_OFFSET_Y;
```

否则修复后本体上移，残影仍下沉，会产生拖影错位。

### P0：同步剑尖 / 剑气计算

`calcSwordTipWorld()` 中也有 SKILL1 的 bobY：

```java
} else if (state == State.SKILL1) {
    bobY = 5.0;
}
```

这里需要同步改成同一偏移，否则剑气拖尾、墨痕生成位置会和人物画面脱节。

### P1：按阶段设置 J 技能视觉偏移

如果统一 `-14px` 后起手或收招显得浮，可以改成帧阶段偏移：

```text
起手帧：-8px
命中帧：-16px
收招帧：-10px
```

建议新增方法：

```java
private double getSkill1VisualOffsetY(int timer) {
    if (timer <= 6) return -8.0;
    if (timer <= 15) return -16.0;
    return -10.0;
}
```

本体、残影、剑尖计算都调用同一个方法，避免三套数值漂移。

### P1：给 HUD 和战斗层留安全间距

当前角色脚底离真气条太近。后续可考虑引入视觉地面线：

```java
private static final int VISUAL_FLOOR_Y = GamePanel.GROUND_Y - 14;
```

技能帧渲染参考 `VISUAL_FLOOR_Y`，物理和碰撞仍使用 `GROUND_Y`。这样能从架构上避免大动作压进 HUD。

### P2：素材锚点方案

长期应避免“图片底部就是脚底”的假设。技能素材需要统一脚底锚点：

- 每个 cell 保持同尺寸。
- 角色脚底落在固定基线。
- 墨痕、衣摆、剑光不要作为脚底锚点的一部分。
- 不要在 cell 底部写标签或额外装饰。

如果素材无法统一，代码侧需要为每个技能帧提供 anchor 元数据。

---

## 四、建议修复顺序

1. 新增 `SKILL1_VISUAL_OFFSET_Y` 或 `getSkill1VisualOffsetY(timer)`。
2. 修改 `draw()` 中 SKILL1 的 `bobY`。
3. 修改 `updateShadows()` 中 SKILL1 残影的 `sf.bobY`。
4. 修改 `calcSwordTipWorld()` 中 SKILL1 的 `bobY`。
5. 编译：

```bash
mvn compile
```

6. 运行并截图复核：

```bash
mvn exec:java
```

复核重点：

- J 命中帧人物下半身不再被真气条遮挡。
- 黑色斩痕不再压进 HUD。
- 残影与本体不分离。
- 剑气拖尾仍从剑尖附近生成。
- 命中判定和打击手感不变。

---

## 五、验收标准

修复完成后，至少保留以下截图用于对比：

```text
J_READY      释放前站位
J_START      起手突进帧
J_HIT        命中帧
J_RECOVER    收招帧
```

验收条件：

- `J_HIT` 中人物完整可见，脚部和衣摆不被 HUD 遮挡。
- `J_HIT` 中斩痕不侵入真气条。
- `J_START -> J_HIT -> J_RECOVER` 没有明显向下坠落感。
- 伤害数字、连击、粒子反馈仍与命中同步。
