# 刀客运行验证 · UI 缩放与技能释放修复方案

记录时间：2026-06-14  
验证对象：当前 `feature/multi-character-engine` 工作区，刀客 `孤刀·裴渊`

## 一、运行与截图记录

运行命令：

```bash
mvn exec:java
```

运行日志观察：

- Maven 启动成功，未看到 Java 栈异常。
- 固定出现本机 Maven settings 警告：`Unrecognised tag: 'blocked'`，位置在 `/Users/zhcho/Desktop/zhcho/apache-maven-3.6.3/conf/settings.xml`，不属于项目代码问题。
- macOS 偶发输出：`error messaging the mach port for IMKCFRunLoopWakeUpReliable`，属于输入法/键盘事件层提示，当前未看到它导致 Java 异常。
- 验证时多次遇到多个 Java/Swing 窗口或截图预览抢焦点，容易把按键打到非游戏窗口。后续做截图验证前要先清掉旧 `mvn exec:java` / IntelliJ GameLauncher 实例，或用自动化 harness 直接驱动 `GamePanel`。

截图证据保存在：

| 截图 | 说明 |
|---|---|
| `captures/saber-runtime-review/01_after_switch_c_center_crop.png` | 成功切到刀客，显示 6 槽刀客 HUD 与怒气条。 |
| `captures/saber-runtime-review/02_after_j_chain_center_crop.png` | 连按 J 后只稳定打出单段，怒气只到 12，J 连段容错偏低。 |
| `captures/saber-runtime-review/10_skill_h_real_center_crop.png` | H/K/I/U/O 连续验证时，技能标签与预期按键不稳定，说明快速技能序列反馈不够清晰。 |
| `captures/saber-runtime-review/12_skill_i_real_center_crop.png` | I 崩刀可释放并进冷却，但 O 槽在怒气未满/狂战状态显示上存在不一致风险。 |
| `captures/saber-runtime-review/41_live_after_second_c_center_crop.png` | 刀客怒气 95/100 时，O 槽仍高亮，说明 HUD 觉醒/可用判断和刀客资源状态没有完全对齐。 |

## 二、确认的问题

### 1. HUD 缩放和层级拥挤

现象：

- 左上教学面板固定宽高，覆盖面积过大，和角色切换飘字、章节印章、连击文字产生重叠。
- 底部技能栏仍用固定 `slotW=55`、`slotH=55`、`gap=15`，对 6 槽刀客基本可用，但加到 8 槽剑客时右下区域过密。
- 资源条直接用技能槽总宽，文本贴近游戏画面下缘；刀客怒气文字、O 槽锁定文案、冷却秒数在快速战斗中不容易读。

代码落点：

- `src/GamePanel.java` 的 `drawHUD()` 中，技能槽和资源条用固定像素布局。
- `drawHUD()` 内章节印章固定在 `stampY = 25`，左上教学面板也固定绘制，二者没有避让关系。

修复方向：

1. 把 HUD 分成三个互不覆盖区域：左上说明区、顶部章法/连击区、底部资源技能区。
2. 增加 `HUD_SCALE` 或按 `GamePanel.WIDTH/HEIGHT` 计算槽位尺寸：`slotW/slotH/gap/font` 统一从一个布局函数输出。
3. 教学面板默认缩短，只保留核心键位；详细说明改成 `F3` 或调试面板显示。
4. 技能槽文案分层：上方键位、中央状态（冷却/满怒/资源不足）、底部技能名，避免同一位置既显示锁定又显示冷却。

### 2. 刀客觉醒/狂战判断来源不一致

现象：

- 截图中出现过怒气未满时 O 槽高亮，或者狂战/满怒状态文案不一致的问题。
- 刀客的觉醒应该来自 `Player.isBerserk`，但 HUD 和部分战斗逻辑仍用 `comboCount >= 15`。

代码落点：

- `src/GamePanel.java`：`drawHUD()` 里 `boolean isAwakened = comboCount >= 15;`
- `src/Player.java`：`update()` 里 `boolean isAwakened = world.getComboCount() >= 15;`
- `src/Player.java` 还有多处 `world.getComboCount() >= 15` 用于残影、绘制或伤害表现。

修复方向：

1. `GamePanel.drawHUD()` 改为使用 `player.isAwakened()`，不要自己按 combo 推断。
2. `Player.update()` 内统一用 `isAwakened()`，让剑客走 combo，刀客走 `isBerserk`。
3. 全局审计 `world.getComboCount() >= 15`：只有章法/连击 UI 用 combo，其余角色状态都应改成 `player.isAwakened()` 或角色资源模型判断。
4. O 槽可用状态不要用槽位下标 `i == 5/6`，改为 `sk.id.equals("O") && canCastUltimate(sk)`。

### 3. J 连段容错偏低

现象：

- 连按 `J` 三次时，实测容易只出第一段，怒气只增长到 12。
- 当前连段窗口对自动化和真实玩家都偏窄，玩家很难从画面判断何时能接第二/第三段。

代码落点：

- `src/Player.java` 的 `trySkill1()`、`SKILL1` 状态分支、`chainWindowTimer`、`transitionToRecover(6, 3)`。
- J 三段共用 `skill1Stage`，但输入在 `RECOVER` 末尾窗口外容易丢。

修复方向：

1. J 连段输入单独做“下一段缓存”：在 `SKILL1/RECOVER` 中按 J 时，只要处于该招大窗口，就记录 `pendingSkill1Chain=true`。
2. 收招进入可接段时优先消费缓存，避免玩家必须卡最后 3 帧。
3. HUD 或角色脚下增加短暂“可续”提示，例如 J 槽边框闪烁，而不是只靠章法圆章。
4. 刀客 J 的三段动画和剑客三段要分别校准命中帧，避免厚刀动作还没读清就进入后摇。

### 4. 技能释放反馈不稳定

现象：

- 连续按 `H/K/I/U/O` 时，截图中容易看到上一个技能残留标签，而不是当前按下技能。
- `castLabelCooldown` 会节流飘字，导致快速技能序列里新技能名被吞。
- H 碾步、K 铁山式如果没有明确命中/格挡事件，画面很难判断是否成功释放。
- U 拔刀有 15 帧后才命中，早帧和待机区别不够明显；如果资源不足或恢复窗口不可释放，只看到 HUD 状态变化，失败原因不够突出。

代码落点：

- `src/Player.java` 的 `spawnCastLabel()` 使用全局 `castLabelCooldown`。
- `trySkill2/5/6/7/8()` 分别处理 K/U/H/O/I，释放失败只走通用 `showHint()`，但快速序列会被 `hintCooldown` 抑制。
- `getActiveSkillFrame()` 对刀客 H/K/U/O 有专门选帧，但释放反馈没有统一事件记录。

修复方向：

1. 技能名飘字改为“同类替换”而不是全局吞掉：新技能释放时可以替换上一条 cast label。
2. 每个技能增加短暂本地释放状态：`lastCastSkillId/lastCastTimer`，HUD 槽同步高亮对应技能 12-18 帧。
3. H 增加地面拖痕和明显位移 ghost，K 增加防御 stance 光圈/霸体提示，即使未被木桩反击也能看懂释放成功。
4. U 的 0-11 帧增加蓄力半拔刀特效或残影线；命中帧再给强斩线，避免早帧像站立。
5. O 失败时独立提示“需满怒/狂战”，不要被普通 `hintCooldown` 吞掉。

### 5. 验证流程需要去焦点依赖

现象：

- 本次截图验证多次遇到 Codex 图片预览或旧 Java 窗口抢焦点，造成按键打错对象。
- 这会放大“技能没释放”的误判概率。

修复方向：

1. 增加一个只用于验证的 `SkillCaptureHarness`，直接构造 `GamePanel/Player/Dummy`，按帧推进并导出 PNG，不依赖 macOS 前台焦点。
2. harness 支持指定角色、技能键、初始资源、木桩模式、起始距离，例如：

```bash
mvn -Dexec.mainClass=src.SkillCaptureHarness -Dexec.args="saber U rage=100 frame=15" exec:java
```

3. 人工实机仍保留，但作为最终感觉验证；技能帧、HUD 缩放、资源状态优先用 harness 生成稳定截图。

## 三、建议修复顺序

1. **先修状态判断**：`drawHUD()` 和 `Player.update()` 改用 `player.isAwakened()/isAwakened()`，审计所有 combo 推断觉醒的地方。
2. **再修 O 槽和资源 UI**：抽 `canCastUltimate()`，O 锁定/高亮/文案只从同一个函数取，避免“怒气 95 但 O 高亮”。
3. **修技能释放反馈**：新增 `lastCastSkillId/lastCastTimer`，让 HUD 和飘字准确显示最近释放技能；调整 `castLabelCooldown` 策略。
4. **修 J 连段输入**：扩大 J 链缓存窗口，增加“可续”可视提示。
5. **整理 HUD 布局**：做 `HudLayout` 小结构，统一计算槽位、资源条、说明面板和章法印章的位置。
6. **补验证 harness**：用固定帧截图覆盖 `saber J/H/K/I/U/O`，再人工跑一遍确认真实手感。

## 四、验收标准

- 切刀客后 HUD 只显示 6 个刀客技能和怒气条，不再出现剑客资源/技能残留。
- 怒气未满且非狂战时，O 槽只显示锁定；满怒或狂战时才高亮可释放。
- `J` 三段在正常连按下能稳定进入 1/2/3 段，且每段命中/怒气增长可见。
- `H/K/I/U/O` 每次释放都有对应技能槽高亮和正确技能名，不被上一个技能标签覆盖。
- U 的早帧能看出“拔刀蓄力”，O 的起手/下劈/落地三段可读。
- `mvn exec:java` 实机运行无 Java 异常；harness 截图与实机截图里的角色尺寸、脚底基线、HUD 状态一致。
