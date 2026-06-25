package src;

import java.awt.Color;
import java.awt.BasicStroke;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Transparency;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import javax.swing.JPanel;

public class GamePanel extends JPanel implements Runnable, KeyListener, World {
    public static final int WIDTH = 800;
    public static final int HEIGHT = 500;
    public static final int GROUND_Y = 380;

    // —— 房间系统（v4）：训练房 ↔ BOSS 房，木桩右侧入口步入即切换 ——
    public static final int ROOM_TRAINING = 0;
    public static final int ROOM_BOSS = 1;
    public static final int PORTAL_W = 46;
    public static final int TRAIN_PORTAL_X = WIDTH - 60; // 训练房右侧（木桩之后）入口
    public static final int BOSS_RETURN_X = 14;          // BOSS 房左侧返回入口
    public int currentRoom = ROOM_TRAINING;
    private int transitionCooldown = 0;
    private static final Color BOSS_SKY_TOP = new Color(26, 10, 14);
    private static final Color BOSS_SKY_BOTTOM = new Color(58, 18, 22);
    private static final java.awt.GradientPaint BOSS_SKY =
        new java.awt.GradientPaint(0, 0, BOSS_SKY_TOP, 0, GROUND_Y, BOSS_SKY_BOTTOM);
    private static final Color BOSS_GROUND_FILL = new Color(30, 14, 16);
    private static final Color BOSS_GROUND_LINE = new Color(96, 42, 46);
    private static final int MAX_PARTICLES = 220;
    private static final int MAX_LEAVES = 90;
    private static final BasicStroke GROUND_STROKE = new BasicStroke(2.0f);
    private static final Font TITLE_FONT = new Font("SimHei", Font.BOLD, 20);
    private static final Font INSTRUCTION_FONT = new Font("SimHei", Font.PLAIN, 13);
    private static final Font BOARD_TITLE_FONT = new Font("SimHei", Font.BOLD, 13);
    private static final Font BOARD_TEXT_FONT = new Font("SimHei", Font.PLAIN, 12);
    private static final Font AWAKENED_FONT = new Font("SimHei", Font.BOLD, 16);
    private static final Font STATE_FONT = new Font("SimHei", Font.BOLD, 14);
    private static final Font COMBO_FONT = new Font("STKaiti", Font.BOLD, 46); // 国风楷体连击数（替代原 Georgia 斜体街机感）
    private static final Font RANK_FONT = new Font("SimHei", Font.BOLD, 18);
    private static final Font STAMP_FONT = new Font("SimHei", Font.BOLD, 18);
    private static final BasicStroke STAMP_ACTIVE_STROKE = new BasicStroke(2.0f);
    private static final BasicStroke STAMP_INACTIVE_STROKE = new BasicStroke(1.0f);
    private static final Font QI_FONT = new Font("SimHei", Font.BOLD, 10);
    private static final Font SWORD_INTENT_FONT = new Font("SimHei", Font.BOLD, 9);
    private static final Font CD_FONT = new Font("Arial", Font.BOLD, 12);
    private static final Font SLOT_KEY_FONT = new Font("SimHei", Font.BOLD, 11);
    private static final Font SLOT_NAME_FONT = new Font("SimHei", Font.PLAIN, 10);
    private static final Font DEBUG_FONT = new Font("Arial", Font.PLAIN, 11);

    // 每帧复用的渲染颜色，避免逐帧new Color造成GC压力
    private static final Color GROUND_FILL_COLOR = new Color(40, 40, 45);
    private static final Color GROUND_LINE_COLOR = new Color(60, 60, 65);
    private static final Color SKILL3_DIM_MASK_COLOR = new Color(12, 12, 18, 195);
    private static final Color INK_OVERLAY_COLOR = new Color(20, 20, 25, 30);
    private static final Color TITLE_COLOR = new Color(235, 235, 215);
    private static final Color INSTRUCTION_COLOR = new Color(214, 214, 208); // 提亮，配合底板在浅色水墨上可读
    private static final Color HELP_PANEL_COLOR = new Color(0, 0, 0, 120);    // 操作说明半透明底板
    private static final Color QI_LABEL_COLOR = new Color(120, 195, 255);     // 内力标签（区别于剑意）
    private static final Color QI_BAR_FLASH_COLOR = new Color(255, 70, 70);   // 内力不足时红色描边
    private static final Color SLOT_KEY_DIM_COLOR = new Color(135, 155, 135); // 不可用技能的暗色键位角标
    private static final Color BOARD_BG_COLOR = new Color(35, 35, 45, 180);
    private static final Color BOARD_BORDER_COLOR = new Color(100, 100, 115);
    private static final Color AWAKENED_GOLD_COLOR = new Color(255, 180, 0);
    private static final Color STATE_SKILL1_COLOR = new Color(180, 230, 255);
    private static final Color STATE_SKILL2_COLOR = new Color(150, 255, 180);
    private static final Color STATE_DODGE_COLOR = new Color(130, 220, 255);
    private static final Color COMBO_CINNABAR_COLOR = new Color(196, 40, 32); // 国风朱砂连击色（替代街机橙）
    private static final Color COMBO_BAR_GOLD_COLOR = new Color(255, 215, 0);
    private static final Color COMBO_BAR_ORANGE_COLOR = new Color(255, 165, 0);
    private static final Color RANK_GRAY_COLOR = new Color(180, 180, 180);
    private static final Color RANK_GREEN_COLOR = new Color(120, 220, 100);
    private static final Color RANK_BLUE_COLOR = new Color(100, 190, 255);
    private static final Color RANK_ORANGE_COLOR = new Color(255, 140, 0);
    private static final Color RANK_GOLD_COLOR = new Color(255, 215, 0);
    private static final Color RANK_GOLD_PALE_COLOR = new Color(255, 245, 180);
    private static final Color QI_BAR_BG_COLOR = new Color(20, 20, 25, 220);
    private static final Color QI_BAR_FILL_COLOR = new Color(0, 140, 255);
    private static final Color QI_BAR_FILL_AWAKENED_COLOR = new Color(200, 170, 50); // 觉醒时真气条暗金色
    private static final Color QI_BAR_BORDER_COLOR = new Color(60, 100, 160);
    private static final Color SWORD_INTENT_BG_COLOR = new Color(20, 20, 25, 220);
    private static final Color SWORD_INTENT_FILL_COLOR = new Color(175, 238, 238); // Cyan-white
    private static final Color SWORD_INTENT_BORDER_COLOR = new Color(127, 255, 212); // Aquamarine
    private static final Color SWORD_INTENT_GOLD_COLOR = new Color(255, 215, 0); // Gold
    private static final Color AWAKENED_SCREEN_BORDER_COLOR = new Color(255, 180, 0, 35); // 觉醒屏幕边缘金色边框
    private static final Color SLOT_BG_COLOR = new Color(25, 25, 30, 220);
    private static final Color SLOT_BORDER_COLOR = new Color(80, 80, 90);
    private static final Color CD_MASK_COLOR = new Color(10, 10, 15, 180);
    private static final Color CD_TEXT_COLOR = new Color(255, 140, 0);
    private static final Color READY_FLASH_COLOR = new Color(255, 255, 255, 130);
    private static final Color SLOT_CAST_FLASH_COLOR = new Color(255, 215, 0, 72);
    private static final Color DEBUG_TEXT_COLOR = new Color(255, 255, 255, 180);
    private static final GradientPaint FALLBACK_SKY_GRADIENT =
            new GradientPaint(0, 0, new Color(15, 15, 25), 0, HEIGHT, new Color(30, 30, 45));
    private static final Color MOON_GLOW_INNER_COLOR = new Color(255, 255, 240, 20);
    private static final Color MOON_GLOW_OUTER_COLOR = new Color(255, 255, 240, 10);
    private static final Color[] FLASH_COLOR_CACHE = new Color[256];
    static {
        for (int i = 0; i < 256; i++) {
            FLASH_COLOR_CACHE[i] = new Color(255, 255, 255, i);
        }
    }

    private Thread gameThread;
    private volatile boolean running = false;
    private final int FPS = 60;
    
    // 游戏实体与列表
    private Player player;
    private Dummy dummy;
    private Boss boss; // BOSS 房间的敌人（v5）
    // 粒子系统：update 列表保存权威状态，render 列表是每帧发布给 EDT 的稳定快照。
    private List<Particle> particlesUpdate = new ArrayList<>();
    private volatile List<Particle> particlesRender = new ArrayList<>();
    private final List<Particle> pendingParticles = new ArrayList<>();
    private final int[] particleCounts = new int[Particle.Type.values().length];
    private boolean sweepingParticles = false; // 粒子压缩遍历进行中（仅游戏线程读写）

    // 屏幕震动
    private int shakeDuration = 0;
    private int shakeIntensity = 0;

    // 连击计数
    private int comboCount = 0;
    private int comboResetTimer = 0; // 连击有效倒计时
    private final int COMBO_MAX_TIME = 120; // 2秒无受击则连击归零
    private boolean transcendTriggered = false; // 「天人合一」30连击全屏事件门闩

    // 全屏闪烁透明度
    private int flashAlpha = 0;

    // 非阻塞命中停顿：暂停战斗实体，保留重绘、粒子、闪光和震动。
    private int hitStopFrames = 0;
    private int slowMoFrames = 0;       // 慢放剩余帧数（半速推进战斗）
    private boolean slowMoToggle = false;

    // 练功房伤害统计
    private long totalDamage = 0;
    private long dpsStartTime = 0;
    private double currentDps = 0.0;
    private int maxCombo = 0;

    // 技能按键只在首次按下时触发，避免长按自动连放。
    private boolean skill1Held = false;
    private boolean skill2Held = false;
    private boolean skill3Held = false;
    private boolean skill4Held = false;
    private boolean skill5Held = false;
    private boolean skill6Held = false;
    private boolean skill7Held = false;
    private boolean skill8Held = false;
    private boolean dodgeLeftHeld = false;
    private boolean dodgeRightHeld = false;
    private boolean debugHeld = false;

    // 简易性能观察
    private int displayFps = 0;
    private int framesThisSecond = 0;
    private long fpsWindowStart = System.nanoTime();
    private double lastLoopMs = 0.0;
    private boolean debugVisible = false;
    private int frameCounter = 0; // HUD 动画用通用帧计数器
    private boolean prevUltimateReady = false;

    // 水墨风背景图片
    private BufferedImage bgImage;

    // HUD字符串缓存：仅在数值变化时重建，避免每帧拼接/格式化
    private String hudDamageStr;
    private long hudDamageValue = -1;
    private String hudDpsStr;
    private long hudDpsTenths = -1;
    private String hudMaxComboStr;
    private int hudMaxComboValue = -1;
    private String hudQiStr;
    private int hudQiValue = -1;
    private String hudSwordIntentStr;
    private int hudSwordIntentValue = -1;
    private String hudComboStr;
    private int hudComboValue = -1;
    // 技能格冷却秒数字符串缓存（按槽位；仅在显示的整十分秒变化时重建，避免每帧 String.format）
    private final String[] hudSlotCdStr = new String[16];
    private final int[] hudSlotCdTenths = new int[16];
    { java.util.Arrays.fill(hudSlotCdTenths, -1); }

    public GamePanel() {
        setPreferredSize(new Dimension(WIDTH, HEIGHT));
        setBackground(new Color(25, 25, 30));
        setFocusable(true);
        addKeyListener(this);

        // 加载背景图片：一次性预缩放到绘制尺寸（原图1024x1024，逐帧实时缩放代价高），
        // 并把原本每帧叠加的水墨灰罩直接烘焙进背景。
        try {
            BufferedImage raw = ImageIO.read(new File("assets/ink_background.png"));
            if (raw != null) {
                BufferedImage scaled = ImageUtils.scaleToCompatible(raw, WIDTH, GROUND_Y, Transparency.OPAQUE);
                Graphics2D bg = scaled.createGraphics();
                bg.setColor(INK_OVERLAY_COLOR);
                bg.fillRect(0, 0, WIDTH, GROUND_Y);
                bg.dispose();
                bgImage = scaled;
            }
        } catch (Exception e) {
            System.err.println("加载背景图片失败: " + e.getMessage());
        }

        // 初始化实体
        player = new Player(this);
        dummy = new Dummy(550, GROUND_Y - 180, this); // 放在右侧，脚底贴紧地面380
        boss = new Boss(520, GROUND_Y - 230, this);   // BOSS 房间敌人（v5）
    }
    
    public void startGame() {
        running = true;
        gameThread = new Thread(this);
        gameThread.start();
        requestFocusInWindow();
    }

    /** 纯逻辑：根据当前房间与玩家中心X，返回应切换到的房间（-1 表示不切换）。可单测。 */
    static int nextRoomOnOverlap(int room, double playerLeft, double playerRight) {
        // 用身体边缘与入口区重叠判定：玩家 X 被夹在 [0, WIDTH-width]，中心永远到不了最右，
        // 原来用「中心 > TRAIN_PORTAL_X(740)」导致走到底也进不去（bug）。改用右/左缘触门。
        if (room == ROOM_TRAINING && playerRight > TRAIN_PORTAL_X) return ROOM_BOSS;        // 右缘触到右侧入口
        if (room == ROOM_BOSS && playerLeft < BOSS_RETURN_X + PORTAL_W) return ROOM_TRAINING; // 左缘触到返回门
        return -1;
    }

    /** 每帧检测：玩家走进入口则切换房间（带冷却，避免落地后立刻反向触发）。 */
    private void checkRoomTransition() {
        if (transitionCooldown > 0) { transitionCooldown--; return; }
        int next = nextRoomOnOverlap(currentRoom, player.x, player.x + player.width);
        if (next >= 0) enterRoom(next);
    }

    /** 切换房间并把玩家放到新房间入口处，过场闪白。 */
    private void enterRoom(int room) {
        currentRoom = room;
        transitionCooldown = 36;
        triggerFlash(170);
        if (room == ROOM_BOSS) {
            player.x = 90;
            player.hp = player.maxHp; // 进房满血
            boss.resetForFight();     // BOSS 满血重整
            spawnParticle(Particle.createSpecialText(player.x, player.y - 50, "步入 · 魔渊", new Color(230, 80, 80)));
        } else {
            player.x = TRAIN_PORTAL_X - player.width - 24;
            spawnParticle(Particle.createSpecialText(player.x, player.y - 50, "返回 · 演武场", new Color(120, 200, 255)));
        }
        player.depthY = Player.DEPTH_BOTTOM;
        player.y = player.depthY - player.height;
        player.vx = 0;
        player.vy = 0;
        player.state = Player.State.IDLE;
        resetCombo();
    }

    /** 按房间绘制天空/地面/入口（从 paintComponent 抽出，便于无头渲染测试）。 */
    void drawRoomScene(Graphics2D g2d, int room) {
        if (room == ROOM_BOSS) {
            g2d.setPaint(BOSS_SKY);
            g2d.fillRect(0, 0, WIDTH, GROUND_Y);
            g2d.setColor(BOSS_GROUND_FILL);
            g2d.fillRect(0, GROUND_Y, WIDTH, HEIGHT - GROUND_Y);
            g2d.setColor(BOSS_GROUND_LINE);
            g2d.setStroke(GROUND_STROKE);
            g2d.drawLine(0, GROUND_Y, WIDTH, GROUND_Y);
            drawDepthFloor(g2d);
            drawPortal(g2d, BOSS_RETURN_X, "← 返回演武场", new Color(120, 200, 255));
        } else {
            drawBackground(g2d);
            g2d.setColor(GROUND_FILL_COLOR);
            g2d.fillRect(0, GROUND_Y, WIDTH, HEIGHT - GROUND_Y);
            g2d.setColor(GROUND_LINE_COLOR);
            g2d.setStroke(GROUND_STROKE);
            g2d.drawLine(0, GROUND_Y, WIDTH, GROUND_Y);
            drawPortal(g2d, TRAIN_PORTAL_X, "魔渊入口 →", new Color(230, 90, 90));
        }
    }

    /** 入口光门（占位视觉，后续美术交给 antigravity）。 */
    void drawPortal(Graphics2D g2d, int px, String label, Color color) {
        int ph = 120, py = GROUND_Y - ph;
        g2d.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 70));
        g2d.fillRoundRect(px, py, PORTAL_W, ph, 38, 38);
        g2d.setColor(color);
        g2d.setStroke(GROUND_STROKE);
        g2d.drawRoundRect(px, py, PORTAL_W, ph, 38, 38);
        g2d.setFont(STATE_FONT);
        g2d.drawString(label, px - 24, py - 8);
    }

    /** BOSS 房间的玩家气血条（简单 HUD；真实美术交给 antigravity）。 */
    private void drawBossHud(Graphics2D g2d) {
        int barW = 220, barH = 14, bx = 20, by = HEIGHT - 38;
        g2d.setColor(new Color(0, 0, 0, 150));
        g2d.fillRect(bx - 4, by - 20, barW + 8, barH + 26);
        g2d.setColor(new Color(225, 225, 225));
        g2d.setFont(STATE_FONT);
        g2d.drawString("玩家气血 " + player.hp + "/" + player.maxHp, bx, by - 5);
        g2d.setColor(Color.DARK_GRAY);
        g2d.fillRect(bx, by, barW, barH);
        double pct = Math.max(0.0, Math.min(1.0, (double) player.hp / player.maxHp));
        g2d.setColor(new Color(70, 200, 90));
        g2d.fillRect(bx, by, (int) (barW * pct), barH);
        g2d.setColor(Color.BLACK);
        g2d.drawRect(bx, by, barW, barH);
    }

    private boolean isGameThread() {
        return Thread.currentThread() == gameThread;
    }

    private void addToUpdateList(Particle p) {
        if (particlesUpdate.size() >= MAX_PARTICLES) {
            Particle removed = particlesUpdate.remove(0);
            particleCounts[removed.type.ordinal()]--;
        }
        particlesUpdate.add(p);
        particleCounts[p.type.ordinal()]++;
    }

    private void mergePendingParticles() {
        synchronized (pendingParticles) {
            for (Particle p : pendingParticles) {
                addToUpdateList(p);
            }
            pendingParticles.clear();
        }
    }
    
    @Override
    public void run() {
        double drawInterval = 1000000000.0 / FPS;
        double delta = 0;
        long lastTime = System.nanoTime();
        long currentTime;
        
        while (running) {
            long loopStart = System.nanoTime();
            currentTime = System.nanoTime();
            delta += (currentTime - lastTime) / drawInterval;
            lastTime = currentTime;

            int updateCount = 0;
            while (delta >= 1) {
                update();
                delta--;
                updateCount++;
                if (updateCount >= 5) {
                    delta = 0;
                    break;
                }
            }

            if (updateCount > 0) {
                repaint();
                framesThisSecond++;
                long now = System.nanoTime();
                if (now - fpsWindowStart >= 1000000000L) {
                    displayFps = framesThisSecond;
                    framesThisSecond = 0;
                    fpsWindowStart = now;
                }
            }

            lastLoopMs = (System.nanoTime() - loopStart) / 1000000.0;

            // 按"距下一帧应触发"的剩余时间休眠，替代固定2ms轮询：
            // 空闲唤醒次数从约500次/秒降到约60-120次/秒，降低CPU占用；
            // sleep精度误差由delta累加器自然吸收。
            try {
                long sleepMs = (long) ((1.0 - delta) * drawInterval) / 1000000L;
                if (sleepMs > 2) {
                    Thread.sleep(sleepMs - 1); // 留1ms余量抵消sleep唤醒误差
                } else {
                    Thread.sleep(1);
                }
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
        }
    }
    
    private void update() {
        frameCounter++;
        boolean inHitStop = hitStopFrames > 0;
        if (hitStopFrames > 0) {
            hitStopFrames--;
        }

        // 慢放：命中高潮（完美招架 / 终结技 / 奥义）时以半速推进战斗，营造电影感。
        // 不阻塞循环——仅每隔一帧跳过一次实体更新；渲染、粒子、闪光、震屏照常全速。
        boolean slowMoSkip = false;
        if (slowMoFrames > 0) {
            slowMoFrames--;
            slowMoToggle = !slowMoToggle;
            slowMoSkip = !slowMoToggle;
        }

        // 更新震动
        if (shakeDuration > 0) {
            shakeDuration--;
        }
        
        // 递减全屏闪烁透明度
        if (flashAlpha > 0) {
            flashAlpha -= 8;
            if (flashAlpha < 0) flashAlpha = 0;
        }

        if (!inHitStop && !slowMoSkip) {
            // 更新连击计时器
            if (comboCount > 0) {
                comboResetTimer--;
                if (comboResetTimer <= 0) {
                    comboCount = 0;
                    transcendTriggered = false;
                }
            }

            // 随机产生落叶；技能高峰期降低背景粒子压力。
            ThreadLocalRandom rnd = ThreadLocalRandom.current();
            double leafChance = player.state == Player.State.SKILL3 ? 0.025 : 0.06;
            if (rnd.nextDouble() < leafChance && countParticlesOfType(Particle.Type.LEAF) < MAX_LEAVES) {
                double spawnX = rnd.nextDouble() * WIDTH;
                spawnParticle(Particle.createLeaf(spawnX, -15));
            }

            // 计算 DPS
            if (totalDamage > 0 && dpsStartTime > 0) {
                double elapsedSec = (System.currentTimeMillis() - dpsStartTime) / 1000.0;
                if (elapsedSec > 0.1) {
                    currentDps = totalDamage / elapsedSec;
                } else {
                    currentDps = totalDamage;
                }
            }

            // 更新历史最大连击
            if (comboCount > maxCombo) {
                maxCombo = comboCount;
            }

            // 更新实体
            Dummy target = (currentRoom == ROOM_BOSS) ? boss : dummy;
            player.update(target);
            target.update(player, this); // 训练房=木桩反击；BOSS房=BOSS 攻击玩家
            checkRoomTransition();

            // 奥义可用性检测与就绪提示音
            boolean ultimateReady = isUltimateReady();
            if (ultimateReady && !prevUltimateReady) {
                SoundManager.playSound("ready");
                Skill o = player.moveset.byId("O");
                if (o != null) o.readyFlash = 6;
            }
            prevUltimateReady = ultimateReady;
        }
        
        // 合并 EDT 或上一轮粒子遍历期间提交的待生成粒子
        mergePendingParticles();

        // 更新粒子系统：原地压缩存活粒子后一次性截断尾部，
        // 避免逐个remove(i)在大量粒子同帧过期时反复搬移数组。
        int size = particlesUpdate.size();
        int write = 0;
        sweepingParticles = true;
        try {
            for (int read = 0; read < size; read++) {
                Particle p = particlesUpdate.get(read);
                if (p.update(dummy, this)) {
                    if (write != read) {
                        particlesUpdate.set(write, p);
                    }
                    write++;
                } else {
                    particleCounts[p.type.ordinal()]--;
                }
            }
        } finally {
            sweepingParticles = false;
        }
        if (write < size) {
            particlesUpdate.subList(write, size).clear();
        }
        // 粒子 update 期间若触发新粒子，放到遍历结束后再合并，避免满载移除破坏下标。
        mergePendingParticles();

        // 生成稳定的渲染快照：不复用刚发布给 EDT 的列表，避免渲染线程读到被清空的列表。
        particlesRender = new ArrayList<>(particlesUpdate);
    }
    
    public void triggerScreenShake(int duration) {
        this.shakeDuration = duration;
        this.shakeIntensity = duration; // 震动力度与持续时间成正比
    }

    public void triggerHitStop(int frames) {
        hitStopFrames = Math.max(hitStopFrames, frames);
    }

    @Override
    public void triggerSlowMo(int frames) {
        slowMoFrames = Math.max(slowMoFrames, frames);
    }
    
    public void addCombo() {
        comboCount++;
        comboResetTimer = COMBO_MAX_TIME;
        // 觉醒入场仪式：跨过15连击的瞬间给出明确的音画事件（见设计文档4.2）
        if (comboCount == 15) {
            triggerAwakeningBurst();
        }
        // 「天人合一」时刻：30连击一次性全屏事件，连击归零后才可再次触发
        if (!transcendTriggered && comboCount >= 30) {
            transcendTriggered = true;
            triggerTranscendBurst();
        }
    }

    // 跨过觉醒阈值(15连击)：全屏白闪 + 角色周身金色火花环 + 低音爆
    private void triggerAwakeningBurst() {
        triggerFlash(120);
        SoundManager.playSound("parry_boom");
        double cx = player.x + player.width / 2.0;
        double cy = player.y + player.height / 2.0;
        for (int i = 0; i < 12; i++) {
            double ang = Math.PI * 2.0 * i / 12.0;
            spawnParticle(new Particle(Particle.Type.SPARK, cx, cy,
                    Math.cos(ang) * 6.0, Math.sin(ang) * 6.0 - 2.0, 24, AWAKENED_GOLD_COLOR));
        }
        spawnParticle(Particle.createSpecialText(cx - 55, player.y - 60, "人剑合一!", AWAKENED_GOLD_COLOR));
        pushLeavesRadial(cx, cy, 16, 220);
    }

    // 「天人合一」(30连击)：更强的白闪 + 金色火花环 + 全场落叶风压
    @Override
    public void triggerTranscendBurst() {
        triggerFlash(150);
        SoundManager.playSound("parry_boom");
        double cx = player.x + player.width / 2.0;
        double cy = player.y + player.height / 2.0;
        for (int i = 0; i < 18; i++) {
            double ang = Math.PI * 2.0 * i / 18.0;
            spawnParticle(new Particle(Particle.Type.SPARK, cx, cy,
                    Math.cos(ang) * 8.0, Math.sin(ang) * 8.0 - 2.5, 30, RANK_GOLD_COLOR));
        }
        spawnParticle(Particle.createSpecialText(cx - 60, player.y - 85, "天人合一!", RANK_GOLD_COLOR));
        pushLeavesRadial(cx, cy, 24, 500);
    }

    public void evaluateComboRating(int finalCombo, boolean sancai, boolean yingsha, boolean guizong) {
        if (finalCombo < 3) return;
        
        int matchedCount = 0;
        if (sancai) matchedCount++;
        if (yingsha) matchedCount++;
        if (guizong) matchedCount++;
        
        String rank = "C";
        Color rankColor = Color.LIGHT_GRAY;
        
        if (guizong && finalCombo >= 15) {
            rank = "SS";
            rankColor = new Color(255, 215, 0); // Gold
        } else if (matchedCount >= 2 || finalCombo >= 18) {
            rank = "S";
            rankColor = new Color(255, 69, 0); // OrangeRed
        } else if (finalCombo >= 10 || matchedCount >= 1) {
            rank = "A";
            rankColor = new Color(186, 85, 211); // Purple
        } else if (finalCombo >= 6) {
            rank = "B";
            rankColor = new Color(30, 144, 255); // Blue
        } else if (finalCombo >= 3) {
            rank = "C";
            rankColor = Color.LIGHT_GRAY;
        }
        
        double spawnX = player.x + player.width / 2 - 40;
        double spawnY = player.y - 80;
        spawnParticle(Particle.createSpecialText(spawnX, spawnY, "连招评价: " + rank, rankColor));
        SoundManager.playSound("ready");
    }

    @Override
    public void resetCombo() {
        if (comboCount >= 3) {
            evaluateComboRating(comboCount, player.sancaiMatched, player.yingshaMatched, player.guizongMatched);
        }
        comboCount = 0;
        comboResetTimer = 0;
        transcendTriggered = false;
        player.resetComboStates();
    }

    public int getComboCount() {
        return comboCount;
    }

    public void triggerFlash(int alpha) {
        this.flashAlpha = alpha;
    }

    public void addDamage(int amount) {
        if (totalDamage == 0) {
            dpsStartTime = System.currentTimeMillis();
        }
        totalDamage += amount;
    }

    public void resetDps() {
        totalDamage = 0;
        dpsStartTime = 0;
        currentDps = 0.0;
        maxCombo = 0;
        comboCount = 0;
        comboResetTimer = 0;
        transcendTriggered = false;
    }

    public void pushLeavesRadial(double sourceX, double sourceY, double maxForce, double range) {
        // 游戏线程内调用，直接遍历 update 列表，无需加锁
        for (Particle p : particlesUpdate) {
            if (p.type == Particle.Type.LEAF) {
                double dx = p.x - sourceX;
                double dy = p.y - sourceY;
                double dist = Math.hypot(dx, dy);
                if (dist < range && dist > 1) {
                    double factor = (1.0 - (dist / range)) * maxForce;
                    p.windVx += (dx / dist) * factor;
                    p.windVy += (dy / dist) * factor - 2.5; // Pushed up slightly
                }
            }
        }
    }
    
    // 游戏线程的实体阶段可直接加入；粒子压缩遍历期间或EDT调用时先进入暂存队列，
    // 避免满载移除触发数组搬移，破坏正在进行的读写下标。
    public void spawnParticle(Particle p) {
        if (isGameThread() && !sweepingParticles) {
            addToUpdateList(p);
        } else {
            synchronized (pendingParticles) {
                pendingParticles.add(p);
            }
        }
    }

    private int countParticlesOfType(Particle.Type type) {
        return particleCounts[type.ordinal()];
    }

    @Override
    public boolean isDebugVisible() {
        return debugVisible;
    }
    
    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2d = (Graphics2D) g;
        
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2d.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        
        // 计算屏幕震动偏移
        int offsetX = 0;
        int offsetY = 0;
        ThreadLocalRandom rShake = ThreadLocalRandom.current();
        if (shakeDuration > 0) {
            offsetX = (int) ((rShake.nextDouble() - 0.5) * shakeIntensity);
            offsetY = (int) ((rShake.nextDouble() - 0.5) * shakeIntensity);
        }
        // 命中冻结期叠加高频微抖（±2px），让"咬合"的一瞬更有脆感
        if (hitStopFrames > 0) {
            offsetX += (int) ((rShake.nextDouble() - 0.5) * 4.0);
            offsetY += (int) ((rShake.nextDouble() - 0.5) * 4.0);
        }
        
        g2d.translate(offsetX, offsetY);
        
        // 1+2. 按当前房间绘制天空/地面/入口（v4 房间系统）
        drawRoomScene(g2d, currentRoom);

        // 2.5 绘制大招水墨暗化遮罩 (在施展SKILL3/SKILL7的连击阶段使背景变暗)
        boolean dimBackground = false;
        if (player.state == Player.State.SKILL3 && player.attackTimer >= 4 && player.attackTimer < 175) {
            dimBackground = true;
        } else if (player.state == Player.State.SKILL7 && player.attackTimer >= 1 && player.attackTimer < (player.guizongMatched ? 85 : 75)) {
            dimBackground = true;
        }
        if (dimBackground) {
            g2d.setColor(SKILL3_DIM_MASK_COLOR); // 深色半透明遮罩
            g2d.fillRect(0, 0, WIDTH, HEIGHT);
        }
        
        // 3. 绘制实体
        // 角色接地投影：把角色从繁杂的水墨远景里"拎"出来（图地分离），并锚定脚下位置。
        // 腾空时投影变小变淡，给出高度暗示。
        // 接地投影（先于实体绘制；玩家投影随纵深缩放并落在其纵深地面线上）
        drawGroundShadow(g2d, player.x + player.width / 2.0, player.y + player.height, player.width, player.depthY, player.depthScale());
        if (currentRoom == ROOM_TRAINING) {
            drawGroundShadow(g2d, dummy.getCenterX(), dummy.y + dummy.height, dummy.width, GROUND_Y, 1.0);
            dummy.draw(g2d);
        } else {
            drawGroundShadow(g2d, boss.getCenterX(), boss.y + boss.height, boss.width, GROUND_Y, 1.0);
            boss.draw(g2d);
        }
        player.draw(g2d);
        if (currentRoom == ROOM_BOSS) {
            drawBossHud(g2d);
        }
        
        // 4. 绘制所有特效与粒子（volatile 读渲染列表，无需加锁）
        List<Particle> toDraw = particlesRender;
        for (Particle p : toDraw) {
            p.draw(g2d);
        }
        
        // 4.5 全屏白闪特效
        if (flashAlpha > 0) {
            g2d.setColor(FLASH_COLOR_CACHE[Math.min(255, Math.max(0, flashAlpha))]);
            g2d.fillRect(0, 0, WIDTH, HEIGHT);
        }
        
        // 还原震动偏移以稳定 UI
        g2d.translate(-offsetX, -offsetY);
        
        // 5. 绘制 HUD UI 与技能栏
        drawHUD(g2d);
        if (debugVisible) {
            drawDebugOverlay(g2d);
        }
    }
    
    private void drawBackground(Graphics2D g2d) {
        if (bgImage != null) {
            // 背景已在加载时预缩放并烘焙好水墨灰罩，这里只需1:1拷贝
            g2d.drawImage(bgImage, 0, 0, null);
        } else {
            g2d.setPaint(FALLBACK_SKY_GRADIENT);
            g2d.fillRect(0, 0, WIDTH, HEIGHT);

            g2d.setColor(MOON_GLOW_INNER_COLOR);
            g2d.fillOval(WIDTH / 2 - 120, 50, 240, 240);

            g2d.setColor(MOON_GLOW_OUTER_COLOR);
            g2d.fillOval(WIDTH / 2 - 140, 30, 280, 280);
        }
    }
    
    // 角色脚下的软椭圆投影：anchorX=角色中心X，footY=角色脚底Y，bodyW=角色宽。
    // 用于图地分离与落点锚定；腾空越高投影越小越淡。
    void drawGroundShadow(Graphics2D g2d, double anchorX, double footY, int bodyW, double groundLine, double depthScale) {
        double airGap = Math.max(0, groundLine - footY); // 离地高度（相对当前纵深地面线）
        double t = Math.max(0.0, 1.0 - airGap / 160.0);  // 0(高空)~1(贴地)
        if (t <= 0.02) return;
        double w = bodyW * (0.46 + 0.10 * t) * depthScale; // 2.5D：纵深越远投影越小
        double h = w * 0.20;
        int alpha = (int) (70 * t);
        g2d.setColor(new Color(20, 20, 25, alpha));
        g2d.fillOval((int) (anchorX - w / 2), (int) (groundLine - h / 2), (int) w, (int) h);
    }

    /** 在可走纵深带画几条渐隐横线，暗示 2.5D 地面纵深（BOSS 房用，避免覆盖训练房水墨背景）。 */
    private void drawDepthFloor(Graphics2D g2d) {
        for (int i = 1; i <= 4; i++) {
            int ly = Player.DEPTH_TOP + (GROUND_Y - Player.DEPTH_TOP) * i / 5;
            g2d.setColor(new Color(150, 70, 74, 18 + i * 8));
            g2d.drawLine(0, ly, WIDTH, ly);
        }
    }

    private boolean isUltimateReady() {
        if (player == null || player.fighter == null || player.moveset == null) return false;
        Skill ultimate = player.moveset.byId("O");
        if (ultimate == null || ultimate.cd > 0) return false;
        if ("swordsman".equals(player.fighter.id)) {
            return player.swordIntent >= player.MAX_SWORD_INTENT && player.isAwakened();
        }
        return player.isBerserk || player.rage >= player.MAX_RAGE;
    }

    private void drawHUD(Graphics2D g2d) {
        // 操作说明 / 状态区半透明底板：浅色水墨背景上原本几乎不可读，加暗底提升对比度
        g2d.setColor(HELP_PANEL_COLOR);
        g2d.fillRoundRect(18, 18, 430, 162, 14, 14);

        // 标题
        g2d.setColor(TITLE_COLOR);
        g2d.setFont(TITLE_FONT);
        g2d.drawString("武林演武场 - 攻防演练", 30, 40);

        // 游戏说明
        g2d.setFont(INSTRUCTION_FONT);
        g2d.setColor(INSTRUCTION_COLOR);
        int labelY = 70;
        g2d.drawString("【A/D】移动  【Space】跳跃  【C】切换角色", 30, labelY);
        g2d.drawString("【Q/E】闪到木桩左右侧  【1/2/3】木桩档位", 30, labelY + 20);
        g2d.drawString("【J/K/L/I/U/H/O/P】武功  【F3】调试", 30, labelY + 40);



        // 觉醒状态视觉强化
        boolean isAwakened = player.isAwakened();
        boolean comboAwakened = comboCount >= 15;
        if (isAwakened) {
            // 屏幕四周边缘金色渐变边框
            g2d.setColor(AWAKENED_SCREEN_BORDER_COLOR);
            g2d.fillRect(0, 0, WIDTH, 4);
            g2d.fillRect(0, HEIGHT - 4, WIDTH, 4);
            g2d.fillRect(0, 0, 4, HEIGHT);
            g2d.fillRect(WIDTH - 4, 0, 4, HEIGHT);

            // 人剑合一文字脉动效果
            g2d.setFont(AWAKENED_FONT);
            double pulse = 1.0 + Math.sin(frameCounter * 0.15) * 0.08; // 脉动缩放
            String awakenText = "saber".equals(player.fighter.id)
                    ? "★ 狂战爆发 · 怒气沸腾 (伤害×1.5) ★"
                    : "★ 人剑合一 · 觉醒状态 (伤害×1.5) ★";
            int textX = 30;
            int textY = labelY + 75;
            // 外发光描边
            g2d.setColor(new Color(255, 140, 0, 120));
            for (int ox = -1; ox <= 1; ox++) {
                for (int oy = -1; oy <= 1; oy++) {
                    if (ox != 0 || oy != 0) {
                        g2d.drawString(awakenText, textX + ox, textY + oy);
                    }
                }
            }
            g2d.setColor(AWAKENED_GOLD_COLOR);
            g2d.drawString(awakenText, textX, textY);
        }

        // 出招状态指示器
        g2d.setFont(INSTRUCTION_FONT);
        g2d.setColor(INSTRUCTION_COLOR);
        g2d.drawString("武功状态:", 30, labelY + 94);

        String comboTip = "";
        Color comboTipColor = Color.LIGHT_GRAY;
        switch (player.state) {
            case IDLE: comboTip = "静息凝神"; break;
            case RUN: comboTip = "身手敏捷"; break;
            case SKILL1: comboTip = "saber".equals(player.fighter.id) ? "【起手·劈山三式】" : "【起手·沧海三叠浪】"; comboTipColor = STATE_SKILL1_COLOR; break;
            case SKILL2: comboTip = "saber".equals(player.fighter.id) ? "【转势·铁山式】" : "【武功二：太极化万物】"; comboTipColor = STATE_SKILL2_COLOR; break;
            case SKILL3: comboTip = "【武功三：飞影多重瞬斩】(无敌斩!)"; comboTipColor = Color.YELLOW; break;
            case SKILL4: comboTip = "【武功四：墨影瞬杀】"; comboTipColor = STATE_DODGE_COLOR; break;
            case SKILL5: comboTip = "saber".equals(player.fighter.id) ? "【转势·拔刀一闪】" : "【武功五：御剑诀】(万剑天降)"; comboTipColor = STATE_SKILL1_COLOR; break;
            case SKILL6: comboTip = "saber".equals(player.fighter.id) ? "【承接·碾步】" : "【承接·踏雪穿花步】"; comboTipColor = new Color(200, 255, 230); break;
            case SKILL7: comboTip = "saber".equals(player.fighter.id) ? "【终结·裂地斩】" : "【奥义·万剑归宗】"; comboTipColor = Color.YELLOW; break;
            case SKILL8: comboTip = "saber".equals(player.fighter.id) ? "【转势·崩刀】" : "【转势·剑罡·崩】"; comboTipColor = new Color(150, 220, 255); break;
            case DODGE: comboTip = "【闪身换位】无敌侧滑"; comboTipColor = STATE_DODGE_COLOR; break;
            case RECOVER: comboTip = "硬直恢复中..."; comboTipColor = Color.GRAY; break;
        }
        g2d.setFont(STATE_FONT);
        g2d.setColor(comboTipColor);
        g2d.drawString(comboTip, 95, labelY + 94);
        
        // 连击数 Combo 展示与境界
        if (comboCount > 0) {
            if (hudComboValue != comboCount) {
                hudComboValue = comboCount;
                hudComboStr = comboCount + " 连";
            }
            g2d.setFont(COMBO_FONT);
            // 连击数字外发光描边（国风朱砂/觉醒暗金）
            Color comboColor = comboAwakened ? AWAKENED_GOLD_COLOR : COMBO_CINNABAR_COLOR;
            Color glowColor = comboAwakened ? new Color(255, 180, 0, 100) : new Color(120, 15, 10, 120);
            for (int gx = -2; gx <= 2; gx++) {
                for (int gy = -2; gy <= 2; gy++) {
                    if (Math.abs(gx) + Math.abs(gy) <= 3 && (gx != 0 || gy != 0)) {
                        g2d.setColor(glowColor);
                        g2d.drawString(hudComboStr, WIDTH - 260 + gx, 80 + gy);
                    }
                }
            }
            g2d.setColor(comboColor);
            g2d.drawString(hudComboStr, WIDTH - 260, 80);

            // 连击时间条
            int barW = 200;
            int barH = 4;
            int barX = WIDTH - 260;
            int barY = 95;
            g2d.setColor(Color.DARK_GRAY);
            g2d.fillRect(barX, barY, barW, barH);

            double timePercent = (double) comboResetTimer / COMBO_MAX_TIME;
            g2d.setColor(comboAwakened ? COMBO_BAR_GOLD_COLOR : COMBO_BAR_ORANGE_COLOR);
            g2d.fillRect(barX, barY, (int) (barW * timePercent), barH);

            // 国风连击境界 (Wuxia Combo Ranks)
            String rankText = "";
            Color rankColor = Color.LIGHT_GRAY;
            if (comboCount < 5) {
                rankText = "「初学乍练」";
                rankColor = RANK_GRAY_COLOR;
            } else if (comboCount < 12) {
                rankText = "「登堂入室」";
                rankColor = RANK_GREEN_COLOR;
            } else if (comboCount < 20) {
                rankText = "「炉火纯青」";
                rankColor = RANK_BLUE_COLOR;
            } else if (comboCount < 30) {
                rankText = "「登峰造极」";
                rankColor = RANK_ORANGE_COLOR;
            } else {
                rankText = "「天人合一」";
                if ((System.currentTimeMillis() / 200) % 2 == 0) {
                    rankColor = RANK_GOLD_COLOR;
                } else {
                    rankColor = RANK_GOLD_PALE_COLOR;
                }
            }
            g2d.setFont(RANK_FONT);
            g2d.setColor(rankColor);
            g2d.drawString(rankText, WIDTH - 260, 122);
        }

        // 绘制底部技能快捷栏 (Skill Slots with CD display)
        int skillCount = player.moveset.skills.size();
        int slotGap = skillCount >= 8 ? 10 : 15;
        int slotW = skillCount >= 8 ? 52 : 55;
        int slotH = 55;
        int slotY = HEIGHT - 85;
        
        int rightEdge = WIDTH - 20;
        int totalWidth = skillCount * slotW + (skillCount - 1) * slotGap;
        int startX = rightEdge - totalWidth;

        // —— 动态资源条 ——
        int barX = startX;
        int barW = totalWidth;

        if ("swordsman".equals(player.fighter.id)) {
            // Render Qi and Intent bars exactly as before
            int qiBarY = slotY - 25;
            int qiBarH = 7;
            int siBarY = slotY - 13;
            int siBarH = 7;

            if (hudQiValue != player.qi) {
                hudQiValue = player.qi;
                hudQiStr = "内力 " + player.qi + " / 100";
            }
            if (hudSwordIntentValue != player.swordIntent) {
                hudSwordIntentValue = player.swordIntent;
                hudSwordIntentStr = "剑意 " + player.swordIntent + " / 100";
            }
            
            // 标签行
            g2d.setFont(QI_FONT);
            g2d.setColor(QI_LABEL_COLOR);
            g2d.drawString(hudQiStr, barX, slotY - 31);
            g2d.setColor(SWORD_INTENT_BORDER_COLOR);
            g2d.drawString(hudSwordIntentStr, barX + 150, slotY - 31);

            // 内力条
            g2d.setColor(QI_BAR_BG_COLOR);
            g2d.fillRect(barX, qiBarY, barW, qiBarH);
            g2d.setColor(isAwakened ? QI_BAR_FILL_AWAKENED_COLOR : QI_BAR_FILL_COLOR);
            g2d.fillRect(barX, qiBarY, (int) (barW * ((double) player.qi / player.MAX_QI)), qiBarH);
            g2d.setColor(player.qiFlash > 0 ? QI_BAR_FLASH_COLOR : QI_BAR_BORDER_COLOR);
            g2d.drawRect(barX, qiBarY, barW, qiBarH);

            // 剑意条
            g2d.setColor(SWORD_INTENT_BG_COLOR);
            g2d.fillRect(barX, siBarY, barW, siBarH);
            int siFillW = (int) (barW * ((double) player.swordIntent / player.MAX_SWORD_INTENT));
            if (siFillW > 0) {
                boolean isSiFull = player.swordIntent == player.MAX_SWORD_INTENT;
                g2d.setColor(isSiFull && isAwakened ? SWORD_INTENT_GOLD_COLOR : SWORD_INTENT_FILL_COLOR);
                g2d.fillRect(barX, siBarY, siFillW, siBarH);
            }
            g2d.setColor(player.swordIntent == player.MAX_SWORD_INTENT && isAwakened ? SWORD_INTENT_GOLD_COLOR : SWORD_INTENT_BORDER_COLOR);
            g2d.drawRect(barX, siBarY, barW, siBarH);

            // 50% 蓄势标记
            if (player.swordIntent >= 50) {
                g2d.setFont(SWORD_INTENT_FONT);
                g2d.setColor(SWORD_INTENT_GOLD_COLOR);
                g2d.drawString("蓄", barX + barW / 2 - 4, siBarY + siBarH);
            }
        } else {
            // Render Saber Rage bar
            int rageBarY = slotY - 18;
            int rageBarH = 8;
            String rageStr = "怒气 " + player.rage + " / 100";
            if (isAwakened) {
                rageStr = "怒气 100 / 100 [狂战]";
            }

            g2d.setFont(QI_FONT);
            g2d.setColor(new Color(230, 60, 60)); // Crimson/Red for rage
            g2d.drawString(rageStr, barX, slotY - 26);

            // Background
            g2d.setColor(new Color(40, 20, 20));
            g2d.fillRect(barX, rageBarY, barW, rageBarH);

            // Fill
            double percent = (double) player.rage / 100.0;
            if (isAwakened) percent = 1.0;
            g2d.setColor(isAwakened ? new Color(255, 60, 0) : new Color(200, 40, 40));
            g2d.fillRect(barX, rageBarY, (int) (barW * percent), rageBarH);

            // Border
            g2d.setColor(isAwakened ? new Color(255, 120, 0) : new Color(120, 30, 30));
            g2d.drawRect(barX, rageBarY, barW, rageBarH);
        }

        for (int i = 0; i < skillCount; i++) {
            Skill sk = player.moveset.skills.get(i);
            int slotX = startX + i * (slotW + slotGap);
            boolean recentlyCast = player.lastCastTimer > 0 && sk.id != null && sk.id.equals(player.lastCastSkillId);

            // 背景
            g2d.setColor(SLOT_BG_COLOR);
            g2d.fillRect(slotX, slotY, slotW, slotH);
            if (recentlyCast) {
                g2d.setColor(SLOT_CAST_FLASH_COLOR);
                g2d.fillRect(slotX, slotY, slotW, slotH);
            }

            // 描边
            boolean isOReady = "O".equals(sk.id) && isUltimateReady();
            if (isOReady) {
                g2d.setColor(SWORD_INTENT_GOLD_COLOR);
            } else {
                g2d.setColor(SLOT_BORDER_COLOR);
            }
            g2d.drawRect(slotX, slotY, slotW, slotH);

            // 冷却刚转好的就绪闪白（数据驱动：取自该槽对应 Skill）
            int readyFlash = player.moveset.skills.get(i).readyFlash;
            if (readyFlash > 0) {
                g2d.setColor(READY_FLASH_COLOR);
                g2d.fillRect(slotX, slotY, slotW, slotH);
            }

            String key = "";
            String name = "";
            double cdPercent = 0.0;
            String cdStr = null;

            // 数据驱动：键位/简称/冷却全部取自该槽对应的 Skill
            key = sk.keyLabel;
            name = sk.name;
            if ("O".equals(sk.id)) {
                // 奥义：用资源门槛(满资源/狂战)替代冷却，未满足时格子锁定
                boolean canCastO = isUltimateReady();
                if (!canCastO) {
                    cdPercent = 1.0;
                    cdStr = "swordsman".equals(player.fighter.id) ? "意/醒" : "满怒";
                }
            } else if (sk.cdMax > 0 && sk.cd > 0) {
                cdPercent = (double) sk.cd / sk.cdMax;
                int tenths = (int) Math.round(sk.cd * 10.0 / 60.0);
                if (hudSlotCdTenths[i] != tenths) {
                    hudSlotCdTenths[i] = tenths;
                    hudSlotCdStr[i] = String.format("%.1fs", tenths / 10.0);
                }
                cdStr = hudSlotCdStr[i];
            }

            // 绘制冷却遮罩 + 剩余秒数 / 解锁条件
            if (cdPercent > 0) {
                g2d.setColor(CD_MASK_COLOR);
                int maskH = (int) (slotH * cdPercent);
                g2d.fillRect(slotX, slotY + (slotH - maskH), slotW, maskH);

                if (cdStr != null) {
                    g2d.setFont(CD_FONT);
                    g2d.setColor(CD_TEXT_COLOR);
                    int strW = g2d.getFontMetrics().stringWidth(cdStr);
                    g2d.drawString(cdStr, slotX + (slotW - strW) / 2, slotY + 32);
                }
            }

            // 键位角标始终显示（不可用时暗色）
            g2d.setFont(SLOT_KEY_FONT);
            g2d.setColor(cdPercent > 0 ? SLOT_KEY_DIM_COLOR : Color.GREEN);
            g2d.drawString(key, slotX + 5, slotY + 15);
            
            // 绘制技能简称
            g2d.setFont(SLOT_NAME_FONT);
            g2d.setColor(cdPercent > 0 ? Color.GRAY : Color.LIGHT_GRAY);
            int nameW = g2d.getFontMetrics().stringWidth(name);
            g2d.drawString(name, slotX + (slotW - nameW) / 2, slotY + slotH - 8);
        }

        // 绘制「起·承·转·合」印章指示器
        int stampSize = 32;
        int stampSpacing = 16;
        int totalStampW = 4 * stampSize + 3 * stampSpacing;
        int stampStartX = WIDTH - totalStampW - 30;
        int stampY = 24;
        
        String[] chapters = {"起", "承", "转", "合"};
        g2d.setFont(STAMP_FONT);
        for (int idx = 0; idx < 4; idx++) {
            String ch = chapters[idx];
            boolean active = player.isComboChapterActive(ch);
            int sx = stampStartX + idx * (stampSize + stampSpacing);
            
            // Draw stamp background circle or square
            if (active) {
                // 脉冲金色外光环：让已点亮的章节"呼吸"，强化"我正在走一条套路"的即时认知
                double pulse = 0.5 + 0.5 * Math.sin(frameCounter * 0.2);
                int glow = (int) (3 + pulse * 4);          // 外扩 3~7px
                int glowAlpha = (int) (55 + pulse * 95);   // 55~150
                g2d.setColor(new Color(255, 215, 0, glowAlpha));
                g2d.fillOval(sx - glow, stampY - glow, stampSize + glow * 2, stampSize + glow * 2);

                g2d.setColor(new Color(180, 20, 20, 220)); // Warm dark red stamp
                g2d.fillOval(sx, stampY, stampSize, stampSize);
                g2d.setColor(new Color(255, 215, 0)); // Gold border
                g2d.setStroke(STAMP_ACTIVE_STROKE);
                g2d.drawOval(sx, stampY, stampSize, stampSize);
                g2d.setColor(Color.WHITE); // White text
            } else {
                g2d.setColor(new Color(80, 80, 80, 100)); // Semi-transparent gray
                g2d.fillOval(sx, stampY, stampSize, stampSize);
                g2d.setColor(new Color(150, 150, 150, 120));
                g2d.setStroke(STAMP_INACTIVE_STROKE);
                g2d.drawOval(sx, stampY, stampSize, stampSize);
                g2d.setColor(new Color(180, 180, 180)); // Light gray text
            }
            
            // Draw Chinese character centered
            int charW = g2d.getFontMetrics().stringWidth(ch);
            int charH = g2d.getFontMetrics().getAscent();
            g2d.drawString(ch, sx + (stampSize - charW) / 2, stampY + (stampSize + charH) / 2 - 3);
        }
    }

    private void drawDebugOverlay(Graphics2D g2d) {
        g2d.setFont(DEBUG_FONT);
        g2d.setColor(DEBUG_TEXT_COLOR);
        g2d.drawString(String.format("FPS %d  loop %.2fms  hit-stop %d", displayFps, lastLoopMs, hitStopFrames), WIDTH - 190, 20);
    }
    
    // 键盘监听实现
    @Override
    public void keyPressed(KeyEvent e) {
        int code = e.getKeyCode();
        if (code == KeyEvent.VK_A || code == KeyEvent.VK_LEFT) {
            player.keyLeft = true;
        }
        if (code == KeyEvent.VK_D || code == KeyEvent.VK_RIGHT) {
            player.keyRight = true;
        }
        if (code == KeyEvent.VK_W || code == KeyEvent.VK_UP) {
            player.keyUp = true;
        }
        if (code == KeyEvent.VK_S || code == KeyEvent.VK_DOWN) {
            player.keyDown = true;
        }
        if (code == KeyEvent.VK_SPACE) {
            player.keyJump = true;
        }
        if (code == KeyEvent.VK_F3 && !debugHeld) {
            debugHeld = true;
            debugVisible = !debugVisible;
        }
        if (code == KeyEvent.VK_R) {
            resetDps();
        }
        if (code == KeyEvent.VK_Q && !dodgeLeftHeld) {
            dodgeLeftHeld = true;
            player.keyDodgeLeft = true;
        }
        if (code == KeyEvent.VK_E && !dodgeRightHeld) {
            dodgeRightHeld = true;
            player.keyDodgeRight = true;
        }
        if (code == KeyEvent.VK_J && !skill1Held) {
            skill1Held = true;
            player.keySkill1 = true;
        }
        if (code == KeyEvent.VK_K && !skill2Held) {
            skill2Held = true;
            player.keySkill2 = true;
        }
        if (code == KeyEvent.VK_L && !skill3Held) {
            skill3Held = true;
            player.keySkill3 = true;
        }
        if (code == KeyEvent.VK_I && !skill4Held) {
            skill4Held = true;
            player.keySkill4 = true;
        }
        if (code == KeyEvent.VK_U && !skill5Held) {
            skill5Held = true;
            player.keySkill5 = true;
        }
        if (code == KeyEvent.VK_H && !skill6Held) {
            skill6Held = true;
            player.keySkill6 = true;
        }
        if (code == KeyEvent.VK_O && !skill7Held) {
            skill7Held = true;
            player.keySkill7 = true;
        }
        if (code == KeyEvent.VK_P && !skill8Held) {
            skill8Held = true;
            player.keySkill8 = true;
        }
        // 角色切换按键：C 键
        if (code == KeyEvent.VK_C) {
            if (player.state == Player.State.IDLE || player.state == Player.State.RUN) {
                player.switchCharacter();
                resetDps();
            }
        }
        // 木桩强度档位切换（重复按同档不生效，避免按键连发反复重置）
        if (code == KeyEvent.VK_1 && dummy.getMode() != Dummy.MODE_TRAINING) {
            dummy.setMode(Dummy.MODE_TRAINING);
            resetDps();
            spawnParticle(Particle.createSpecialText(dummy.x + 10, dummy.y - 50, "演武木桩", Color.WHITE));
        }
        if (code == KeyEvent.VK_2 && dummy.getMode() != Dummy.MODE_IRON) {
            dummy.setMode(Dummy.MODE_IRON);
            resetDps();
            spawnParticle(Particle.createSpecialText(dummy.x - 40, dummy.y - 50, "精铁木桩 · 血量×3 反击提速!", Color.ORANGE));
        }
        if (code == KeyEvent.VK_3 && dummy.getMode() != Dummy.MODE_STILL) {
            dummy.setMode(Dummy.MODE_STILL);
            resetDps();
            spawnParticle(Particle.createSpecialText(dummy.x - 50, dummy.y - 50, "演武靶 · 不反击 / 不破碎（连续测试武功）", new Color(120, 220, 160)));
        }
    }
    
    @Override
    public void keyReleased(KeyEvent e) {
        int code = e.getKeyCode();
        if (code == KeyEvent.VK_A || code == KeyEvent.VK_LEFT) {
            player.keyLeft = false;
        }
        if (code == KeyEvent.VK_D || code == KeyEvent.VK_RIGHT) {
            player.keyRight = false;
        }
        if (code == KeyEvent.VK_W || code == KeyEvent.VK_UP) {
            player.keyUp = false;
        }
        if (code == KeyEvent.VK_S || code == KeyEvent.VK_DOWN) {
            player.keyDown = false;
        }
        if (code == KeyEvent.VK_SPACE) {
            player.keyJump = false;
        }
        if (code == KeyEvent.VK_F3) {
            debugHeld = false;
        }
        if (code == KeyEvent.VK_Q) {
            dodgeLeftHeld = false;
            player.keyDodgeLeft = false;
        }
        if (code == KeyEvent.VK_E) {
            dodgeRightHeld = false;
            player.keyDodgeRight = false;
        }
        if (code == KeyEvent.VK_J) {
            skill1Held = false;
            player.keySkill1 = false;
        }
        if (code == KeyEvent.VK_K) {
            skill2Held = false;
            player.keySkill2 = false;
        }
        if (code == KeyEvent.VK_L) {
            skill3Held = false;
            player.keySkill3 = false;
        }
        if (code == KeyEvent.VK_I) {
            skill4Held = false;
            player.keySkill4 = false;
        }
        if (code == KeyEvent.VK_U) {
            skill5Held = false;
            player.keySkill5 = false;
        }
        if (code == KeyEvent.VK_H) {
            skill6Held = false;
            player.keySkill6 = false;
        }
        if (code == KeyEvent.VK_O) {
            skill7Held = false;
            player.keySkill7 = false;
        }
        if (code == KeyEvent.VK_P) {
            skill8Held = false;
            player.keySkill8 = false;
        }
    }
    
    @Override
    public void keyTyped(KeyEvent e) {}
}
