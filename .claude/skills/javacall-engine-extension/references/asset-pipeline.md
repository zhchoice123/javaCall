# 素材管线（角色帧图 + UI）

把 Gemini/美术出的图稳定接进引擎。完整出图规格见 `docs/asset-generation-prompts-for-gemini.md` 与
`docs/character-animation-consistency-plan.md` 第八节；视觉规范见 `docs/visual-style-guide-and-art-spec.md`。

## 角色 / 技能 sheet（走去白底 + 统一锚点）

**出图硬约束（否则切图必歪）**：
- 1024×1024，纯白背景（供边缘泛洪抠底），规整等分网格，cell 内**不写文字/水印/边框**。
- 同一画师、同描边、同色板、同头身比；**每 cell 角色脚底落在同一基准线、水平居中、像素高度统一**。
- 角色内部避免大面积纯白（会被泛洪误抠）；衣袂飞白收在 cell 内别被网格裁断。

**接入**：
1. 放 `assets/hero_*.png`。
2. `Player` 构造里 `loadAndSliceSkillSheet("assets/hero_xxx_sheet.png", layout)`：
   - layout 0=1×3 横排，1/2=2×2（第3帧左下/右下），3=3×3，4=2×3 取上半——按你的网格选/加。
   - 内部：切片 → 单元去白底 → 紧贴裁剪 → `normalizeFramesBottomCenter(frames, width, height)` 统一**等比缩放（同图集一个系数，保相对大小）+ 水平居中 + 底部基线对齐**。
3. 在 `getActiveSkillFrame` 加该状态的选帧逻辑。

**为什么必须 normalize**：历史上每帧独立紧贴裁剪 + 非等比拉伸到同框，导致同招内身体忽大忽小、脚底上下跳。`normalizeFramesBottomCenter` 是根治方案（见 `character-animation-consistency-plan.md`）。**别在 `draw()` 给手绘帧再加 squash/tilt**，只允许纯位移 bobY。

## 角色设定表（新角色出图前先写）
| 字段 | 主角基准 |
|---|---|
| 形象 | 年轻男性剑客、高马尾、垂一缕发丝 |
| 服装 | 白灰水墨汉服、深色腰带、青玉饰（唯一淡青点缀） |
| 装备 | 黑靴、带华丽护手的钢制直剑 |
| 画风 | 写意水墨、单色黑灰墨调、纯白底 |
| 禁止 | 半身裁切、换脸、换衣、现代/科幻/欧美重甲、灰格背景、写字 |
新角色提示词必须继承同一组设定，保证 IDLE→技能不“换人”。

## UI 素材（保 alpha，**不要**去白底）
- 卷轴边框、印章、木牌等 UI 图要**真 alpha 透明 PNG**，色板限墨黑/宣纸米白/朱砂/暗金/青玉，不写字。
- **加载必须绕开 `removeCheckerboardBackground`**（它会误抠浅色纸纹）——用保 alpha 的 `ImageIO.read`+`scaleToCompatible` 路径（项目目前缺这条 `loadUI`，需要时先加）。
- 9-slice 拉伸、印章叠白字阴文等用法见 `docs/visual-style-guide-and-art-spec.md`。

## 性能
所有图加载期一次性预缩放（`loadAndCleanImage(path, drawW, drawH)` 取 2× 兼顾 Retina），运行时只小图 blit；背景预缩放并把覆盖层烘焙进去，每帧一次 drawImage。
