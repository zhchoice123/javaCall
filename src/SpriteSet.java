package src;

import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;

/**
 * 一个角色的全部精灵帧。加载仍走 ImageUtils.loadAndSliceSkillSheet + normalizeFramesBottomCenter
 * （统一锚点）；这里只持有切好的帧，按 sheetKey 取（与 Skill.sheetKey 对应）。
 */
public class SpriteSet {
    public BufferedImage baseImage;
    public BufferedImage whiteShadowFrame;
    public BufferedImage[] idleFrames;
    public BufferedImage[] runFrames;
    public final Map<String, BufferedImage[]> skillFrames = new HashMap<>();

    public BufferedImage[] skill(String sheetKey) {
        return skillFrames.get(sheetKey);
    }
}
