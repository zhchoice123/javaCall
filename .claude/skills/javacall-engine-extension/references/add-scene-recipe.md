# 配方：新增/更换场景、背景、环境

场景由「背景图 + 地面 + 暗场遮罩 + 环境粒子（落叶/月晕）+ 接地投影」叠出。全在 `GamePanel`。
先读 `docs/visual-style-guide-and-art-spec.md` 对齐水墨·金石画风。

## 关键坐标/常量
- `WIDTH` / `HEIGHT`：画布尺寸（构造期 `setPreferredSize`）。
- `GROUND_Y = 380`：地面线 y。**角色/木桩脚底贴这条线**（木桩 `new Dummy(550, GROUND_Y-180, this)`）。
- `MAX_LEAVES = 90`：落叶粒子上限。

## 1. 换背景图
- 放 `assets/your_bg.png`。
- 构造期一次性预缩放并烘焙（**禁止每帧缩放整图**）：仿照现有
  `BufferedImage raw = ImageIO.read(new File("assets/ink_background.png"));`
  `BufferedImage scaled = ImageUtils.scaleToCompatible(raw, WIDTH, GROUND_Y, Transparency.OPAQUE);`
  背景只铺到 `GROUND_Y` 以上的“天空/远景”区；任何半透明覆盖层（雾、暗角、月）在构造期就**烘焙进 `scaled`**，运行时 `drawBackground` 只做一次 `drawImage`。
- 画风：水墨远山、留白、轻灰阶、少量青色点缀；纯远景，**不要喧宾夺主压住角色活动带**（中下部要留得出主体）。

## 2. 地面
`paintComponent` 里 `fillRect(0, GROUND_Y, WIDTH, HEIGHT-GROUND_Y)`（`GROUND_FILL_COLOR`）+ `drawLine(0,GROUND_Y,WIDTH,GROUND_Y)`（`GROUND_LINE_COLOR` + `GROUND_STROKE`）。换地面质感就改这两笔或铺一张预缩放的地面贴图。

## 3. 暗场遮罩（聚焦大招）
大招/奥义连击期把背景压暗以突出动作：现有 `SKILL3_DIM_MASK_COLOR` 半透明黑，在 SKILL3/SKILL7 的特定帧区间 `fillRect(0,0,WIDTH,HEIGHT)`。新过场/聚焦时刻可复用此手法（条件判断 + 一笔半透明矩形）。

## 4. 环境粒子（落叶 / 月晕 / 自定义氛围）
- 落叶：`update` 里按概率且 `countParticlesOfType(LEAF) < MAX_LEAVES` 时 `spawnParticle(Particle.createLeaf(x, -15))`；技能高峰期降低生成率以省粒子预算。
- 风压：`pushLeavesRadial(x, y, maxForce, range)` 让落叶被招式吹散。
- 月晕：`drawBackground` 里画 `MOON_GLOW_*` 双层 fillOval。
- 加新氛围粒子＝在 `Particle` 加一个 `Type` + 工厂 + `update`/`draw` 分支，受 `MAX_PARTICLES=220` 上限，遵守“纯视觉”契约。

## 5. 接地投影（已内置）
`drawGroundShadow(g2d, anchorX, footY, bodyW)` 在 `GROUND_Y` 画软椭圆，腾空变小变淡。新可操作角色/敌人也应调它做图地分离与落点锚定。

## 6. 多场景/切换（如要）
当前是单场景常量。要做多场景，建议把“背景图 + GROUND_Y + 氛围参数 + 暗场策略”抽成一个 `Scene` 小结构，`GamePanel` 持当前 `Scene`，`drawBackground`/地面/落叶读它——这属于引擎抽取，**单开任务做，别混进手感修复**（见 `docs/javaCall-engine-extension-skill.md` 第 10.2 何时抽象）。

## 验收
`mvn exec:java` 后看：背景是否压住/吞掉主体、角色脚底是否贴 `GROUND_Y` 不漂浮、暗场是否只在该暗时暗、落叶是否超量掉帧（F3 看 loop ms）、整体画风是否仍是水墨·金石。截图入 `captures/scene-<名>/`。
