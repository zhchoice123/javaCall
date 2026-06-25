package src;

import java.util.ArrayList;
import java.util.List;

/**
 * 一个角色的全部武功 + 资源规则 + 连招阈值。角色 HAS-A Moveset。
 * GamePanel 的输入绑定与 HUD 槽位最终遍历它（取代硬编码 i==n），见 docs/multi-character-architecture.md 步骤②。
 */
public class Moveset {
    public final List<Skill> skills = new ArrayList<>();
    public ResourceModel resources = new ResourceModel();
    public int awakenComboThreshold = 15; // 觉醒/狂战所需连击

    public Moveset add(Skill s) { skills.add(s); return this; }

    /** 按物理键查招式（输入派发用） */
    public Skill byKey(int key) {
        for (Skill s : skills) if (s.key == key) return s;
        return null;
    }

    /** 按 id 查招式（连招/章法/选帧用） */
    public Skill byId(String id) {
        for (Skill s : skills) if (id != null && id.equals(s.id)) return s;
        return null;
    }

    /** 连招标记 → 章法（起/承/转/合）。数据驱动 isComboChapterActive，取代硬编码 tag 映射。 */
    public String chapterForTag(String tag) {
        if (tag == null) return "";
        for (Skill s : skills) {
            if (s.hitTags != null) {
                for (String t : s.hitTags) if (tag.equals(t)) return s.chapter;
            } else if (tag.equals(s.id)) {
                return s.chapter;
            }
        }
        return "";
    }
}
