package src;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * 无头渲染验证 harness：确认刀客（saber）跑动/待机朝向修复，且招式帧朝向不受影响。
 * 不开窗口、不起游戏循环，直接构造 Player 并把若干状态渲染成 PNG，便于截图复核。
 * 运行：mvn -q exec:java -Dexec.mainClass=src.SaberFacingTestHarness
 */
public class SaberFacingTestHarness {

    /** 仅用于满足 Player 构造的 World 依赖；draw() 期间只会回调 isDebugVisible()。 */
    static class StubWorld implements World {
        public void spawnParticle(Particle p) {}
        public void triggerScreenShake(int frames) {}
        public void triggerHitStop(int frames) {}
        public void triggerSlowMo(int frames) {}
        public void triggerFlash(int alpha) {}
        public void addCombo() {}
        public void resetCombo() {}
        public int getComboCount() { return 0; }
        public void addDamage(int amount) {}
        public void pushLeavesRadial(double x, double y, double maxForce, double range) {}
        public boolean isDebugVisible() { return false; }
        public void triggerTranscendBurst() {}
    }

    static void renderShot(Player p, Player.State st, boolean facingRight,
                           int attackTimer, String outName) throws Exception {
        int W = 340, H = 360;
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(232, 228, 218)); // 浅米色底，便于看水墨深色主体
        g.fillRect(0, 0, W, H);
        g.setColor(new Color(120, 180, 120));
        g.drawLine(W / 2, 0, W / 2, H); // 中线参考

        p.state = st;
        p.facingRight = facingRight;
        p.attackTimer = attackTimer;
        p.x = W / 2 - p.width / 2;
        p.y = H - p.height - 20;
        p.draw(g);

        g.dispose();
        File out = new File("captures/saber-facing-fix/" + outName);
        out.getParentFile().mkdirs();
        ImageIO.write(img, "png", out);
        System.out.println("  wrote " + out.getPath());
    }

    /** v2 验证：演武靶（MODE_STILL）连续受击不破碎；对照演武档仍可被击碎。 */
    static void testStillTarget() {
        Dummy still = new Dummy(0, 0, new StubWorld());
        still.setMode(Dummy.MODE_STILL);
        for (int i = 0; i < 20; i++) still.takeDamage(40); // 累计 800 远超 100 maxHp
        boolean persist = (still.hp == still.maxHp);
        System.out.println("[STILL] 20x40 伤害后 hp=" + still.hp + "/" + still.maxHp
                + "  -> " + (persist ? "PASS 常驻不破碎" : "FAIL 仍掉血/破碎"));

        Dummy train = new Dummy(0, 0, new StubWorld());
        train.setMode(Dummy.MODE_TRAINING);
        for (int i = 0; i < 5; i++) train.takeDamage(40); // 200 > 100 maxHp
        System.out.println("[TRAIN] 200 伤害后 hp=" + train.hp
                + "  -> " + (train.hp == 0 ? "PASS 演武档仍可击碎(未被破坏)" : "WARN 未归零"));
    }

    /** v3 验证：2.5D 纵深——近处(下)原尺寸、远处(上)更小更高，脚分别落在两条地面参考线上。 */
    static void renderDepthComparison(Player p) throws Exception {
        int W = 420, H = 440;
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(232, 228, 218));
        g.fillRect(0, 0, W, H);
        g.setColor(new Color(175, 175, 175));
        g.drawLine(0, Player.DEPTH_TOP, W, Player.DEPTH_TOP);       // 远地面线
        g.drawLine(0, Player.DEPTH_BOTTOM, W, Player.DEPTH_BOTTOM); // 近地面线
        g.setColor(new Color(110, 140, 110));
        g.drawString("far DEPTH_TOP", 6, Player.DEPTH_TOP - 4);
        g.drawString("near DEPTH_BOTTOM", 6, Player.DEPTH_BOTTOM - 4);

        p.state = Player.State.RUN;
        p.facingRight = true;
        p.attackTimer = 0;
        p.depthY = Player.DEPTH_BOTTOM; p.x = 270 - p.width / 2; p.y = p.depthY - p.height; p.draw(g); // 近(右)原尺寸
        p.depthY = Player.DEPTH_TOP;    p.x = 120 - p.width / 2; p.y = p.depthY - p.height; p.draw(g); // 远(左)缩小

        g.dispose();
        File out = new File("captures/saber-facing-fix/v3_depth_compare.png");
        out.getParentFile().mkdirs();
        ImageIO.write(img, "png", out);
        System.out.println("  wrote " + out.getPath() + "  (near=1.0 @y=" + Player.DEPTH_BOTTOM
                + ", far=" + Player.DEPTH_SCALE_FAR + " @y=" + Player.DEPTH_TOP + ")");
    }

    /** v4 验证：把训练房 / BOSS 房的场景各渲染一张，确认背景区分 + 入口位置。 */
    static void renderRooms(GamePanel gp) throws Exception {
        int[] rooms = { GamePanel.ROOM_TRAINING, GamePanel.ROOM_BOSS };
        String[] names = { "v4_room_training.png", "v4_room_boss.png" };
        for (int i = 0; i < rooms.length; i++) {
            BufferedImage img = new BufferedImage(GamePanel.WIDTH, GamePanel.HEIGHT, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = img.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            gp.drawRoomScene(g, rooms[i]);
            g.dispose();
            File out = new File("captures/saber-facing-fix/" + names[i]);
            out.getParentFile().mkdirs();
            ImageIO.write(img, "png", out);
            System.out.println("  wrote " + out.getPath());
        }
    }

    /** v4 验证：房间切换纯逻辑（双向 + 不误触发）。 */
    static void testRoomTransition() {
        // 关键回归：玩家 X 被夹在 [0, WIDTH-width]，剑客 x 最大 680→右缘 800。验证走到底能进门。
        int reach = GamePanel.nextRoomOnOverlap(GamePanel.ROOM_TRAINING, 680, 800);
        int t2b = GamePanel.nextRoomOnOverlap(GamePanel.ROOM_TRAINING, 700, 760); // 右缘 760>740
        int tNo = GamePanel.nextRoomOnOverlap(GamePanel.ROOM_TRAINING, 300, 420); // 右缘 420<740
        int b2t = GamePanel.nextRoomOnOverlap(GamePanel.ROOM_BOSS, 30, 90);       // 左缘 30<60
        int bNo = GamePanel.nextRoomOnOverlap(GamePanel.ROOM_BOSS, 300, 420);     // 左缘 300>60
        boolean ok = (reach == GamePanel.ROOM_BOSS && t2b == GamePanel.ROOM_BOSS && tNo == -1
                && b2t == GamePanel.ROOM_TRAINING && bNo == -1);
        System.out.println("[ROOM] 走到底可进门=" + reach + "(期望1) 入口=" + t2b + " 中央=" + tNo
                + " 返回=" + b2t + " BOSS中央=" + bNo + "  -> " + (ok ? "PASS" : "FAIL"));
    }

    /** bugfix 验证：剑客 SKILL4(墨影瞬) 切图帧是否带黑色面板边框（方框）。 */
    static void renderSkill4Frames(String tag) throws Exception {
        Player sw = new Player(new StubWorld()); // 默认=天涯墨客（剑客）
        BufferedImage[] fr = sw.skill4Frames;
        int n = (fr == null) ? 0 : fr.length;
        int W = 130 * Math.max(1, n) + 20, H = 360;
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(45, 30, 55)); // 深紫底：白/黑方框都会很明显
        g.fillRect(0, 0, W, H);
        g.setColor(Color.WHITE);
        if (n == 0) { g.drawString("skill4Frames null/empty", 20, 30); }
        for (int i = 0; i < n; i++) {
            BufferedImage f = fr[i];
            int dw = 120, dh = (int) (dw * (double) f.getHeight() / f.getWidth());
            g.drawImage(f, 10 + i * 130, H - dh - 10, dw, dh, null);
            g.drawString("frame " + i, 12 + i * 130, 20);
        }
        g.dispose();
        File out = new File("captures/saber-facing-fix/skill4_frames_" + tag + ".png");
        out.getParentFile().mkdirs();
        ImageIO.write(img, "png", out);
        System.out.println("  wrote " + out.getPath());
    }

    /** v5 验证：BOSS 可被玩家伤害；玩家可被 BOSS 伤害，力竭即重整满血。 */
    static void testBossAndPlayerDamage() {
        Boss b = new Boss(0, 0, new StubWorld());
        int before = b.hp;
        b.takeDamage(150);
        System.out.println("[BOSS]   受玩家 150 伤害: hp " + before + "→" + b.hp + " (期望 " + (before - 150)
                + ") -> " + (b.hp == before - 150 ? "PASS" : "FAIL"));

        Player ph = new Player(new StubWorld());
        ph.hp = ph.maxHp;
        ph.takePlayerDamage(30);
        boolean afterHit = (ph.hp == 70);
        ph.takePlayerDamage(100); // 70-100<=0 → 力竭重整满血
        boolean reset = (ph.hp == ph.maxHp);
        System.out.println("[PLAYER] 受 30 伤害 hp=" + (afterHit ? 70 : "?") + "，再受 100 力竭重整 hp=" + ph.hp
                + " -> " + ((afterHit && reset) ? "PASS" : "FAIL"));
    }

    /** v5 验证：BOSS 房间 + BOSS 占位剪影 + 玩家同屏渲染一张。 */
    static void renderBossRoom(GamePanel gp, Player p) throws Exception {
        BufferedImage img = new BufferedImage(GamePanel.WIDTH, GamePanel.HEIGHT, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        gp.drawRoomScene(g, GamePanel.ROOM_BOSS);
        Boss b = new Boss(520, GamePanel.GROUND_Y - 230, new StubWorld());
        b.draw(g);
        p.switchToSaber();
        p.state = Player.State.IDLE;
        p.facingRight = true;
        p.depthY = Player.DEPTH_BOTTOM;
        p.x = 120; p.y = p.depthY - p.height;
        p.draw(g);
        g.dispose();
        File out = new File("captures/saber-facing-fix/v5_boss_room.png");
        out.getParentFile().mkdirs();
        ImageIO.write(img, "png", out);
        System.out.println("  wrote " + out.getPath());
    }

    /** v6 验证：接地投影随纵深缩放——远(左)投影小、近(右)投影大，且落在各自纵深地面线。 */
    static void renderDepthShadow(GamePanel gp, Player p) throws Exception {
        int W = 420, H = 440;
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(232, 228, 218));
        g.fillRect(0, 0, W, H);
        g.setColor(new Color(175, 175, 175));
        g.drawLine(0, Player.DEPTH_TOP, W, Player.DEPTH_TOP);
        g.drawLine(0, Player.DEPTH_BOTTOM, W, Player.DEPTH_BOTTOM);
        p.switchToSaber();
        p.state = Player.State.RUN;
        p.facingRight = true;
        p.attackTimer = 0;
        p.depthY = Player.DEPTH_BOTTOM; p.x = 270 - p.width / 2; p.y = p.depthY - p.height; // 近(右)
        gp.drawGroundShadow(g, p.x + p.width / 2.0, p.y + p.height, p.width, p.depthY, p.depthScale());
        p.draw(g);
        p.depthY = Player.DEPTH_TOP;    p.x = 120 - p.width / 2; p.y = p.depthY - p.height; // 远(左)
        gp.drawGroundShadow(g, p.x + p.width / 2.0, p.y + p.height, p.width, p.depthY, p.depthScale());
        p.draw(g);
        g.dispose();
        File out = new File("captures/saber-facing-fix/v6_depth_shadow.png");
        out.getParentFile().mkdirs();
        ImageIO.write(img, "png", out);
        System.out.println("  wrote " + out.getPath());
    }

    public static void main(String[] args) {
        try {
            System.out.println("Saber facing harness: constructing Player...");
            Player p = new Player(new StubWorld());
            p.switchToSaber();
            System.out.println("switched to saber id=" + (p.fighter != null ? p.fighter.id : "?"));
            renderShot(p, Player.State.RUN,  true,  0,  "run_right_SHOULD_face_right.png");
            renderShot(p, Player.State.RUN,  false, 0,  "run_left_SHOULD_face_left.png");
            renderShot(p, Player.State.IDLE, true,  0,  "idle.png");
            renderShot(p, Player.State.SKILL1, true, 10, "skill1_SHOULD_face_right.png");
            System.out.println("-- v2 演武靶持久性测试 --");
            testStillTarget();
            System.out.println("-- v3 2.5D 纵深渲染 --");
            renderDepthComparison(p);
            System.out.println("-- v4 房间系统 --");
            GamePanel gp = new GamePanel();
            testRoomTransition();
            renderRooms(gp);
            System.out.println("-- v5 BOSS --");
            testBossAndPlayerDamage();
            renderBossRoom(gp, p);
            System.out.println("-- v6 2.5D 打磨 --");
            renderDepthShadow(gp, p);
            System.out.println("-- bugfix: SKILL4 方框 + 入口可达 --");
            renderSkill4Frames("after");
            System.out.println("done.");
            System.exit(0); // 触碰 AWT 后 EDT 为非守护线程，需显式退出
        } catch (Throwable t) {
            t.printStackTrace();
            System.exit(1);
        }
    }
}
