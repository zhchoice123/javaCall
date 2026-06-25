package src;

/**
 * 一个武功的「定义 + 运行时态」。取代散落在 Player 里的 trySkillN/performSkillN/常量/CD 字段。
 * 配置阶段填字段，运行期用 cd/readyFlash 记状态。详见 docs/multi-character-architecture.md。
 *
 * 字段用 public 可变，便于在 Moveset 注册时直接 new + 赋值（一次性配置，无需 builder）。
 */
public class Skill {
    // —— 定义（配置期写死）——
    public String id;              // 连招/章法标记，如 "J1" "K" "P"
    public String name;            // HUD 简称，如 "三叠浪"
    public int key;                // KeyEvent.VK_*（0 = 无独立键，靠派生/连招触发）
    public String chapter = "";    // 起/承/转/合；空串 = 不计章法
    public String keyLabel = "";   // HUD 显示的键位字符，如 "J"
    public String[] hitTags;       // 该招产生的连招标记（多段招有多个，如三叠浪 {J1,J2,J3}）；null 时视为 {id}
    public int qiCost = 0;         // 主资源消耗（由角色 ResourceModel 解释）
    public int intentCost = 0;     // 次资源消耗（剑意/怒气等）
    public int cdMax = 0;          // 冷却帧；0 = 无独立冷却
    public double range = 0;       // 施放射程（像素）；0 = 不做距离限制
    public boolean requireFacing = false;
    public SkillTimeline timeline; // 帧时间线（hit/end/cancel）；自定义状态机招式可为 null
    public String sheetKey;        // 取帧用：SpriteSet.skillFrames 的键
    public SkillEffect effect;     // 命中结算钩子；迁移期可为 null（仍走旧状态机）

    // —— 运行时态 ——
    public int cd = 0;             // 当前剩余冷却帧
    public int readyFlash = 0;     // 冷却归零就绪闪白剩余帧

    public Skill() {}

    public Skill(String id, String name, int key, String chapter) {
        this.id = id;
        this.name = name;
        this.key = key;
        this.chapter = chapter == null ? "" : chapter;
    }

    /** 链式配置便捷方法 */
    public Skill cost(int qi, int intent) { this.qiCost = qi; this.intentCost = intent; return this; }
    public Skill cooldown(int frames) { this.cdMax = frames; return this; }
    public Skill reach(double r, boolean facing) { this.range = r; this.requireFacing = facing; return this; }
    public Skill withTimeline(SkillTimeline t) { this.timeline = t; return this; }
    public Skill withSheet(String key) { this.sheetKey = key; return this; }
    public Skill withEffect(SkillEffect e) { this.effect = e; return this; }
    public Skill withKeyLabel(String label) { this.keyLabel = label; return this; }
    public Skill withTags(String... tags) { this.hitTags = tags; return this; }
}
