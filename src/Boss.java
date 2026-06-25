package src;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/**
 * BOSS：魔渊主·赤鬼（低难度第一版）。
 * 复用木桩 {@link Dummy} 的「预警地圈 → 横扫 → 击中玩家」机制（演武档默认会反击=攻击），
 * 但血量更高、带接触伤害 contactDamage（能扣玩家气血）、外形为占位红色剪影。
 * 真实美术（贴图/动作帧）后续交给 antigravity 替换 {@link #image}。
 */
public class Boss extends Dummy {

    public Boss(double x, double y, World world) {
        super(x, y, world);
        this.width = 170;
        this.height = 230;
        this.maxHp = 400;
        this.hp = 400;
        this.contactDamage = 8;            // 横扫命中玩家扣 8 点气血（低难度）
        this.counterAttackCooldown = 150;  // 起手稍慢，给玩家反应/进攻窗口
        this.image = makePlaceholder(width, height);
    }

    /** 进入 BOSS 房时满血重整，清掉预警/攻击/眩晕计时，便于反复进房实战测试。 */
    public void resetForFight() {
        hp = maxHp;
        warningTimer = 0;
        strikeTimer = 0;
        stunTimer = 0;
        counterAttackCooldown = 150;
        knockbackX = 0;
        shakeTime = 0;
    }

    /** 占位剪影：暗红躯干 + 头 + 发光双眼。真实美术交给 antigravity。 */
    private static BufferedImage makePlaceholder(int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(112, 22, 26));
        g.fillRoundRect(w / 5, h / 5, w * 3 / 5, h * 4 / 5, 40, 40);   // 躯干
        g.setColor(new Color(58, 12, 14));
        g.fillOval(w / 3, 8, w / 3, h / 4);                            // 头
        g.setColor(new Color(255, 170, 40));
        int eyeY = h / 8;
        g.fillOval(w * 2 / 5, eyeY, 10, 10);                           // 双眼
        g.fillOval(w * 3 / 5 - 10, eyeY, 10, 10);
        g.dispose();
        return img;
    }
}
