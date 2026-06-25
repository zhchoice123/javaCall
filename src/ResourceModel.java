package src;

import java.util.ArrayList;
import java.util.List;

/**
 * 角色的资源体系声明。不同角色资源不同：
 * 剑客 = 内力 + 剑意；刀客 = 怒气。HUD 按角色声明的资源条数渲染（绘制由 antigravity 负责）。
 * 这里只放数据（id/标签/上限），颜色等视觉留给美术侧。
 */
public class ResourceModel {
    public static class Resource {
        public final String id;     // "qi" / "intent" / "rage"
        public final String label;  // "内力" / "剑意" / "怒气"
        public final int max;
        public Resource(String id, String label, int max) {
            this.id = id;
            this.label = label;
            this.max = max;
        }
    }

    public final List<Resource> resources = new ArrayList<>();

    public ResourceModel add(String id, String label, int max) {
        resources.add(new Resource(id, label, max));
        return this;
    }

    /** 剑客默认资源：内力 + 剑意（与现有 Player 字段对齐） */
    public static ResourceModel swordsman() {
        return new ResourceModel().add("qi", "内力", 100).add("intent", "剑意", 100);
    }

    /** 刀客资源：怒气（命中/受击积累，满怒入狂战） */
    public static ResourceModel saber() {
        return new ResourceModel().add("rage", "怒气", 100);
    }
}
