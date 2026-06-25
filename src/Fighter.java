package src;

/**
 * 一个可操作角色 = 精灵 + 武功 + 资源 + 体型。
 * （命名为 Fighter 而非 Character，避免在 package src 内遮蔽 java.lang.Character。）
 *
 * 抽取完成后 Player 退化为通用载体，持有一个 current Fighter，按它的 Moveset 驱动战斗；
 * 加新角色 = 新建一个 Fighter（新 SpriteSet + 新 Moveset + 资源模型），引擎零改动。
 * 见 docs/multi-character-architecture.md 与 docs/character2-daoke-design-and-art-prompts.md。
 */
public class Fighter {
    public String id;       // "swordsman" / "saber"
    public String name;     // 显示名
    public SpriteSet sprites;
    public Moveset moveset;
    public int width;       // 绘制体型
    public int height;

    public Fighter() {}

    public Fighter(String id, String name, int width, int height) {
        this.id = id;
        this.name = name;
        this.width = width;
        this.height = height;
    }
}
