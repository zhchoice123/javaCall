package src;

/**
 * 招式的命中/施放效果钩子。多角色数据驱动 moveset 的基石：
 * 把"一招做什么"从 Player 的硬编码 performSkillN 中抽出来，挂到 {@link Skill} 上。
 *
 * 迁移期（见 docs/multi-character-architecture.md 步骤①）可直接用 lambda 委托现有
 * performSkillN，实现"行为零变化"：例如 (p,d,w,awk) -> p.performSkill2(d, awk)。
 */
public interface SkillEffect {
    void perform(Player player, Dummy dummy, World world, boolean awakened);
}
