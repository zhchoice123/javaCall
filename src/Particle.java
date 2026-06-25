package src;

import java.awt.Color;
import java.awt.BasicStroke;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.image.BufferedImage;
import java.util.concurrent.ThreadLocalRandom;

public class Particle {
    private static java.awt.image.BufferedImage inkSlashImg;
    static {
        try {
            inkSlashImg = ImageUtils.loadAndCleanImage("assets/ink_brush_slash.png");
        } catch (Exception e) {
            System.err.println("无法加载水墨斩击素材: " + e.getMessage());
        }
    }
    private static final Font CRIT_TEXT_FONT = createChineseFont(Font.BOLD, 26);
    private static final Font DAMAGE_TEXT_FONT = createChineseFont(Font.BOLD, 18);

    private static Font createChineseFont(int style, int size) {
        // 尝试加载中文书法/楷体字体，回退到黑体
        String[] candidates = {"楷体", "KaiTi", "SimKai", "STKaiti", "黑体", "SimHei"};
        for (String name : candidates) {
            Font f = new Font(name, style, size);
            if (!f.getFamily().equals("Dialog") && !f.getFamily().equals("Default")) {
                return f;
            }
        }
        return new Font("SimHei", style, size);
    }
    private static final BasicStroke STROKE_1 = new BasicStroke(1.0f);
    private static final BasicStroke STROKE_1_5 = new BasicStroke(1.5f);
    private static final BasicStroke STROKE_2 = new BasicStroke(2.0f);
    private static final BasicStroke STROKE_2_5 = new BasicStroke(2.5f);
    private static final BasicStroke STROKE_3 = new BasicStroke(3.0f);
    private static final BasicStroke STROKE_4 = new BasicStroke(4.0f);
    private static final BasicStroke STROKE_5 = new BasicStroke(5.0f);

    public enum Type {
        WOOD_CHIP,
        SPARK,
        TEXT,
        SLASH_ARC,
        DUST,
        TAIJI_SYMBOL,
        RAIN_SWORD,
        SLASH_LINE,
        LEAF,
        INK_BRUSH_SLASH,
        INK_TRAIL,
        INK_DROP,
        GROUND_CRACK,
        INK_SPLASH,
        DARK_AURA,
        WHITE_SHADOW
    }

    public Type type;
    public double x, y;
    public double vx, vy;
    public int life;
    public int maxLife;
    public Color color;
    public String text;
    public boolean isCrit;
    public BufferedImage image;
    
    // 用于风压吹散落叶
    public double windVx = 0;
    public double windVy = 0;
    public double rotationAngle = 0;
    public double rotationSpeed = 0;

    // 用于剑气/斩击效果
    public int slashType; // 1, 2, 3 对应三段连击的招式
    public boolean facingRight;
    public double size;

    // 用于太极及御剑雨效果
    public double targetX, targetY;
    public int damage;
    public boolean planted = false; // RAIN_SWORD：是否已插地（落地后短暂停留再化墨消散）

    public Particle(Type type, double x, double y, double vx, double vy, int maxLife, Color color) {
        this.type = type;
        this.x = x;
        this.y = y;
        this.vx = vx;
        this.vy = vy;
        this.life = maxLife;
        this.maxLife = maxLife;
        this.color = color;
    }

    public static Particle createWoodChip(double x, double y) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double vx = (r.nextDouble() - 0.5) * 8;
        double vy = -r.nextDouble() * 6 - 2;
        int life = 20 + r.nextInt(20);
        // 褐色系木屑
        Color color = new Color(120 + r.nextInt(40), 70 + r.nextInt(30), 30);
        return new Particle(Type.WOOD_CHIP, x, y, vx, vy, life, color);
    }

    public static Particle createSpark(double x, double y) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double vx = (r.nextDouble() - 0.5) * 12;
        double vy = (r.nextDouble() - 0.5) * 12;
        int life = 10 + r.nextInt(10);
        // 橙黄色火花
        Color color = new Color(255, 150 + r.nextInt(105), 50);
        return new Particle(Type.SPARK, x, y, vx, vy, life, color);
    }

    public static Particle createDamageText(double x, double y, int damage, boolean isCrit) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double vx = (r.nextDouble() - 0.5) * 2;
        double vy = -3 - r.nextDouble() * 2;
        int life = 45;
        Particle p = new Particle(Type.TEXT, x, y, vx, vy, life, isCrit ? Color.YELLOW : Color.RED);
        p.text = String.valueOf(damage) + (isCrit ? "!" : "");
        p.isCrit = isCrit;
        return p;
    }

    public static Particle createSpecialText(double x, double y, String txt, Color color) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double vx = (r.nextDouble() - 0.5) * 1.5;
        double vy = -2.5 - r.nextDouble() * 1.5;
        int life = 50;
        Particle p = new Particle(Type.TEXT, x, y, vx, vy, life, color);
        p.text = txt;
        p.isCrit = true; // 开启阴影描边样式
        return p;
    }

    public static Particle createDust(double x, double y, boolean moveRight) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double vx = (moveRight ? -1 : 1) * (0.5 + r.nextDouble() * 1.5);
        double vy = -r.nextDouble() * 0.8;
        int life = 12 + r.nextInt(12);
        Color color = new Color(40, 40, 45);
        return new Particle(Type.DUST, x, y, vx, vy, life, color);
    }

    public static Particle createSlashArc(double x, double y, int slashType, boolean facingRight) {
        Particle p = new Particle(Type.SLASH_ARC, x, y, 0, 0, 15, Color.WHITE);
        p.slashType = slashType;
        p.facingRight = facingRight;
        p.size = 120.0;
        return p;
    }

    public static Particle createTaijiSymbol(double x, double y) {
        Particle p = new Particle(Type.TAIJI_SYMBOL, x, y, 0, 0, 30, Color.WHITE);
        p.size = 0.0; // 用 size 作为角度
        return p;
    }

    public static Particle createRainSword(double startX, double startY, double targetX, double targetY, int damage) {
        double vx = (targetX - startX) / 18.0;
        double vy = (targetY - startY) / 18.0;
        Particle p = new Particle(Type.RAIN_SWORD, startX, startY, vx, vy, 60, Color.CYAN);
        p.targetX = targetX;
        p.targetY = targetY;
        p.damage = damage;
        return p;
    }

    public static Particle createSlashLine(double x1, double y1, double x2, double y2) {
        Particle p = new Particle(Type.SLASH_LINE, x1, y1, 0, 0, 8, Color.WHITE);
        p.targetX = x2;
        p.targetY = y2;
        return p;
    }

    public static Particle createLeaf(double x, double y) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double vx = (r.nextDouble() - 0.5) * 1.2;
        double vy = 0.8 + r.nextDouble() * 1.2;
        int life = 180 + r.nextInt(120);
        Color color;
        if (r.nextDouble() < 0.35) {
            color = new Color(170 + r.nextInt(60), 50 + r.nextInt(40), 20);
        } else {
            color = new Color(30 + r.nextInt(45), 110 + r.nextInt(60), 35);
        }
        Particle p = new Particle(Type.LEAF, x, y, vx, vy, life, color);
        p.rotationAngle = r.nextDouble() * Math.PI * 2;
        p.rotationSpeed = (r.nextDouble() - 0.5) * 0.06;
        p.size = 8.0 + r.nextDouble() * 7.0;
        p.windVx = 0;
        p.windVy = 0;
        return p;
    }

    public static Particle createInkBrushSlash(double x1, double y1, double x2, double y2) {
        Particle p = new Particle(Type.INK_BRUSH_SLASH, x1, y1, 0, 0, 18, Color.BLACK);
        p.targetX = x2;
        p.targetY = y2;
        return p;
    }

    public static Particle createWhiteShadow(double x, double y, BufferedImage img, boolean facingRight, int width) {
        Particle p = new Particle(Type.WHITE_SHADOW, x, y, 0, 0, 15, Color.WHITE); // 15帧生存周期 (0.25秒)
        p.image = img;
        p.facingRight = facingRight;
        p.size = width;
        return p;
    }

    public static Particle createInkTrail(double x1, double y1, double x2, double y2, boolean awakened) {
        Particle p = new Particle(Type.INK_TRAIL, x1, y1, 0, 0, 6, awakened ? new Color(60, 50, 20) : new Color(20, 20, 25));
        p.targetX = x2;
        p.targetY = y2;
        return p;
    }

    public static Particle createInkDrop(double x, double y) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double vx = (r.nextDouble() - 0.5) * 3;
        double vy = -r.nextDouble() * 2;
        int life = 25 + r.nextInt(20);
        Particle p = new Particle(Type.INK_DROP, x, y, vx, vy, life, new Color(15, 15, 18));
        p.size = 3.0 + r.nextDouble() * 3.0;
        return p;
    }

    public static Particle createGroundCrack(double x, double y) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        Particle p = new Particle(Type.GROUND_CRACK, x, y, 0, 0, 30, new Color(30, 30, 35));
        p.size = 20 + r.nextDouble() * 25.0; // 最大裂纹半径
        p.rotationAngle = r.nextDouble() * Math.PI; // 整体旋转偏移
        return p;
    }

    public static Particle createInkSplash(double x, double y) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        Particle p = new Particle(Type.INK_SPLASH, x, y, 0, 0, 40, new Color(10, 10, 12));
        p.size = 8.0 + r.nextDouble() * 8.0;
        return p;
    }

    public static Particle createDarkAura(double x, double y) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double vx = (r.nextDouble() - 0.5) * 0.6;
        double vy = -0.8 - r.nextDouble() * 0.8;
        int life = 25 + r.nextInt(15);
        Particle p = new Particle(Type.DARK_AURA, x, y, vx, vy, life, new Color(20, 20, 25));
        p.size = 4.0 + r.nextDouble() * 5.0;
        return p;
    }

    public boolean update(Dummy dummy, GamePanel gp) {
        life--;
        if (life <= 0) return false;

        switch (type) {
            case WOOD_CHIP:
                x += vx;
                y += vy;
                vy += 0.3; // 重力影响
                vx *= 0.98; // 空气阻力
                break;
            case SPARK:
                x += vx;
                y += vy;
                vx *= 0.92;
                vy *= 0.92;
                break;
            case TEXT:
                x += vx;
                y += vy;
                vy += 0.05; // 慢慢减速上升
                break;
            case SLASH_ARC:
                // 剑气在原地或者稍微前移
                x += (facingRight ? 3 : -3);
                break;
            case DUST:
                x += vx;
                y += vy;
                vx *= 0.94;
                vy *= 0.94;
                break;
            case TAIJI_SYMBOL:
                size += 0.05; // 旋转
                break;
            case RAIN_SWORD:
                if (!planted) {
                    x += vx;
                    y += vy;
                    vy += 0.18; // 轻微重力：飞剑下坠呈加速弧线，而非匀速直线（落点仍贴近18帧结算）
                    if (y >= targetY) {
                        // 插地：钉住坐标、清零速度，短暂停留后由 life 衰减化墨消散。
                        // 粒子只表现，命中仍由实体/技能时间线结算（御剑诀契约）。
                        planted = true;
                        y = targetY;
                        vx = 0;
                        vy = 0;
                        if (life > 10) life = 10;
                    }
                }
                break;
            case SLASH_LINE:
            case INK_BRUSH_SLASH:
            case INK_TRAIL:
            case GROUND_CRACK:
                // 静态轨迹，不移动
                break;
            case INK_DROP:
                x += vx;
                y += vy;
                vy += 0.15; // 轻微重力
                vx *= 0.96;
                if (y >= GamePanel.GROUND_Y - 3) {
                    y = GamePanel.GROUND_Y - 3;
                    vy = 0;
                    vx = 0;
                    // 落地后摊平：size 变宽变扁
                    size = Math.max(size * 1.05, size + 0.3);
                }
                break;
            case INK_SPLASH:
                if (maxLife - life < 10) {
                    size += 2.0; // 前10帧扩散
                }
                break;
            case DARK_AURA:
                x += vx;
                y += vy;
                vy *= 0.95;
                vx *= 0.95;
                break;
            case WHITE_SHADOW:
                // 静态白影，不移动，只需等待 life 衰减
                break;
            case LEAF:
                x += vx + Math.sin((double)life / 20.0) * 0.7 + windVx;
                y += vy + windVy;
                rotationAngle += rotationSpeed;
                windVx *= 0.93;
                windVy *= 0.93;
                if (y >= GamePanel.GROUND_Y - 5) {
                    y = GamePanel.GROUND_Y - 5;
                    vy = 0;
                    vx = 0;
                    rotationSpeed *= 0.95;
                }
                break;
        }
        return true;
    }

    public void draw(Graphics2D g2d) {
        double progress = (double) life / maxLife;
        int alpha = (int) (progress * 255);
        if (alpha < 0) alpha = 0;
        if (alpha > 255) alpha = 255;

        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        switch (type) {
            case WOOD_CHIP:
                g2d.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha));
                int chipSize = 4 + (life % 4);
                g2d.fillRect((int) x, (int) y, chipSize, chipSize);
                break;
                
            case SPARK:
                g2d.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha));
                g2d.fillOval((int) x - 2, (int) y - 2, 4, 4);
                break;
                
            case TEXT:
                if (isCrit) {
                    g2d.setFont(CRIT_TEXT_FONT);
                    g2d.setColor(Color.BLACK); // 描边色
                    g2d.drawString(text, (int) x - 1, (int) y + 1);
                    g2d.drawString(text, (int) x + 1, (int) y + 1);
                    g2d.drawString(text, (int) x - 1, (int) y - 1);
                    g2d.drawString(text, (int) x + 1, (int) y - 1);
                    g2d.setColor(new Color(255, 215, 0, alpha)); // 金黄色暴击
                } else {
                    g2d.setFont(DAMAGE_TEXT_FONT);
                    g2d.setColor(new Color(30, 30, 30, alpha)); // 水墨黑伤害
                }
                g2d.drawString(text, (int) x, (int) y);
                // 暴击时附加飞白墨点
                if (isCrit && life == maxLife - 1) {
                    ThreadLocalRandom r = ThreadLocalRandom.current();
                    for (int i = 0; i < 4; i++) {
                        double fx = x + r.nextDouble() * 30 - 10;
                        double fy = y + r.nextDouble() * 10 - 5;
                        Particle splash = new Particle(Type.INK_DROP, fx, fy,
                                (r.nextDouble() - 0.5) * 2, -r.nextDouble(), 8, new Color(20, 20, 25));
                        splash.size = 2.0 + r.nextDouble() * 2.0;
                        GamePanel gp = null; // 无法直接 spawn，跳过；由调用方处理
                    }
                }
                break;
                
            case WHITE_SHADOW:
                if (image != null) {
                    Graphics2D g2 = (Graphics2D) g2d.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    
                    // 渐变淡出透明度
                    float finalAlpha = (float) life / maxLife;
                    if (finalAlpha < 0.0f) finalAlpha = 0.0f;
                    if (finalAlpha > 1.0f) finalAlpha = 1.0f;
                    g2.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, finalAlpha));
                    
                    int drawW = (int) size;
                    int drawH = (int) (size * ((double)image.getHeight() / image.getWidth()));
                    int dx = (int) x - drawW / 2;
                    int dy = (int) y - drawH; // y 为脚底对齐基线
                    
                    if (facingRight) {
                        g2.drawImage(image, dx, dy, drawW, drawH, null);
                    } else {
                        g2.drawImage(image, dx + drawW, dy, -drawW, drawH, null);
                    }
                    g2.dispose();
                }
                break;
                
            case SLASH_ARC:
                g2d.setColor(new Color(255, 255, 255, (int)(progress * 200)));
                
                // 绘制动感的发光刀光弧线
                int sizeInt = (int) size;
                int ax = (int) x - sizeInt / 2;
                int ay = (int) y - sizeInt / 2;
                
                if (slashType == 1) {
                    // 横扫：横向的圆弧劈砍
                    int startAngle = facingRight ? -60 : 120;
                    int extentAngle = facingRight ? 120 : 120;
                    g2d.setStroke(STROKE_4);
                    g2d.draw(new Arc2D.Double(ax, ay, sizeInt, sizeInt, startAngle, extentAngle, Arc2D.OPEN));
                    // 内圈白色更亮
                    g2d.setColor(new Color(180, 230, 255, alpha));
                    g2d.setStroke(STROKE_1_5);
                    g2d.draw(new Arc2D.Double(ax + 10, ay + 10, sizeInt - 20, sizeInt - 20, startAngle, extentAngle, Arc2D.OPEN));
                } else if (slashType == 2) {
                    // 上挑：纵向往上的刀光
                    int startAngle = facingRight ? 30 : 90;
                    int extentAngle = facingRight ? -140 : 140;
                    g2d.setStroke(STROKE_5);
                    g2d.draw(new Arc2D.Double(ax, ay, sizeInt, sizeInt, startAngle, extentAngle, Arc2D.OPEN));
                    
                    g2d.setColor(new Color(255, 100, 100, alpha)); // 红色刀芒
                    g2d.setStroke(STROKE_2);
                    g2d.draw(new Arc2D.Double(ax + 5, ay + 5, sizeInt - 10, sizeInt - 10, startAngle, extentAngle, Arc2D.OPEN));
                } else {
                    // 突刺重击：一道横向贯穿的刺击光线，并在终点有放射状爆裂
                    int length = 150;
                    int px = (int) x + (facingRight ? -30 : 30);
                    int py = (int) y;
                    int targetX = px + (facingRight ? length : -length);
                    
                    g2d.setStroke(new java.awt.BasicStroke(8.0f * (float)progress));
                    g2d.setColor(new Color(220, 240, 255, alpha));
                    g2d.drawLine(px, py, targetX, py);
                    
                    g2d.setStroke(new java.awt.BasicStroke(2.0f * (float)progress));
                    g2d.setColor(Color.WHITE);
                    g2d.drawLine(px, py, targetX, py);
                    
                    // 终点处的冲击波圆环
                    int waveSize = (int) ((1.0 - progress) * 60);
                    g2d.drawOval(targetX - waveSize/2, py - waveSize/2, waveSize, waveSize);
                }
                break;
            case DUST:
                // Ink-style splash dust with fading alpha and organic shape
                int baseSize = (int) ((1.6 - progress) * 15);
                if (baseSize > 0) {
                    // Main ink spot
                    g2d.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), (int) (alpha * 0.45)));
                    g2d.fillOval((int) x - baseSize / 2, (int) y - baseSize / 2, baseSize, baseSize);
                    
                    // Outer faint ink ring (spreading wash)
                    g2d.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), (int) (alpha * 0.15)));
                    int washSize = (int) (baseSize * 1.5);
                    g2d.fillOval((int) x - washSize / 2, (int) y - washSize / 2, washSize, washSize);
                    
                    // Small satellite splatter
                    g2d.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), (int) (alpha * 0.35)));
                    int satSize = baseSize / 3;
                    if (satSize > 0) {
                        g2d.fillOval((int) x - baseSize / 2 + 2, (int) y + baseSize / 3 - 2, satSize, satSize);
                    }
                }
                break;
            case TAIJI_SYMBOL:
                drawSwordShield(g2d, (int) x, (int) y, 65, size, alpha);
                break;
            case RAIN_SWORD: {
                Graphics2D gs = (Graphics2D) g2d.create();
                gs.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                gs.translate(x, y);
                if (!planted) {
                    // 沿飞行方向旋转剑身：不同入射角的飞剑看起来真的"斜插而下"，而非清一色竖直
                    gs.rotate(Math.atan2(vy, vx) - Math.PI / 2);
                    // 身后淡蓝拖影
                    gs.setColor(new Color(120, 200, 255, (int) (alpha * 0.35)));
                    gs.setStroke(STROKE_3);
                    gs.drawLine(0, -48, 0, -25);
                }
                // 剑身（蓝芒 + 白色剑脊高光 + 剑格）
                gs.setColor(new Color(130, 220, 255, alpha));
                gs.setStroke(STROKE_3);
                gs.drawLine(0, -25, 0, 5);
                gs.setColor(Color.WHITE);
                gs.setStroke(STROKE_1);
                gs.drawLine(0, -25, 0, 5);
                gs.setColor(new Color(100, 200, 255, alpha));
                gs.drawLine(-8, -10, 8, -10);
                gs.dispose();
                break;
            }
            case SLASH_LINE:
                // 使用水墨毛笔拉线效果，颜色为深墨色，替代原本的亮蓝色长剑UI
                g2d.setColor(new Color(30, 30, 35, (int)(alpha * 0.95)));
                g2d.setStroke(new java.awt.BasicStroke(6.0f * (float)progress));
                g2d.drawLine((int) x, (int) y, (int) targetX, (int) targetY);
                
                // 辅助半透明灰色虚边，模拟毛笔墨晕效果
                g2d.setColor(new Color(80, 80, 85, (int)(alpha * 0.4)));
                g2d.setStroke(new java.awt.BasicStroke(12.0f * (float)progress));
                g2d.drawLine((int) x, (int) y, (int) targetX, (int) targetY);
                break;
            case INK_TRAIL:
                g2d.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), (int)(alpha * 0.6)));
                g2d.setStroke(new java.awt.BasicStroke(3.0f * (float)progress));
                g2d.drawLine((int) x, (int) y, (int) targetX, (int) targetY);
                break;
            case INK_BRUSH_SLASH:
                if (inkSlashImg != null) {
                    Graphics2D gSlash = (Graphics2D) g2d.create();
                    gSlash.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    
                    double dx = targetX - x;
                    double dy = targetY - y;
                    double dist = Math.hypot(dx, dy);
                    double angle = Math.atan2(dy, dx);
                    
                    gSlash.translate(x, y);
                    gSlash.rotate(angle);
                    gSlash.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, (float)progress));
                    
                    int slashW = (int) dist;
                    int slashH = 45;
                    gSlash.drawImage(inkSlashImg, 0, -slashH / 2, slashW, slashH, null);
                    gSlash.dispose();
                }
                break;
            case INK_DROP:
                g2d.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha));
                int dropW = (int) size;
                int dropH = (int) (size * 0.7);
                g2d.fillOval((int) x - dropW / 2, (int) y - dropH / 2, dropW, dropH);
                break;
            case GROUND_CRACK:
                g2d.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), (int)(alpha * 0.6)));
                g2d.setStroke(STROKE_1_5);
                int crackR = (int) (size * progress);
                for (int i = 0; i < 3; i++) {
                    double baseAngle = rotationAngle + i * (Math.PI * 2.0 / 3.0);
                    double variance = 0.25;
                    int x1 = (int) x;
                    int y1 = (int) y;
                    int x2 = (int) (x + Math.cos(baseAngle - variance) * crackR);
                    int y2 = (int) (y + Math.sin(baseAngle - variance) * crackR);
                    int x3 = (int) (x + Math.cos(baseAngle + variance) * crackR);
                    int y3 = (int) (y + Math.sin(baseAngle + variance) * crackR);
                    g2d.drawLine(x1, y1, x2, y2);
                    g2d.drawLine(x1, y1, x3, y3);
                }
                break;
            case INK_SPLASH:
                int splashR = (int) size;
                g2d.setColor(new Color(20, 20, 25, (int)(alpha * 0.3)));
                g2d.fillOval((int) x - splashR, (int) y - splashR / 2, splashR * 2, splashR);
                g2d.setColor(new Color(10, 10, 12, (int)(alpha * 0.7)));
                g2d.fillOval((int) x - splashR / 2, (int) y - splashR / 4, splashR, splashR / 2);
                break;
            case DARK_AURA:
                g2d.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), (int)(alpha * 0.5)));
                int auraW = (int) (size * 0.6);
                int auraH = (int) (size * 2.2);
                g2d.fillOval((int) x - auraW / 2, (int) y - auraH / 2, auraW, auraH);
                break;
            case LEAF: {
                // 落叶数量大(上限90)，用变换保存/恢复替代每帧克隆Graphics2D，减少对象分配
                AffineTransform savedTransform = g2d.getTransform();
                g2d.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha));
                g2d.translate(x, y);
                g2d.rotate(rotationAngle);

                int lw = (int) size;
                int lh = (int) (size * 0.45);
                g2d.fillOval(-lw / 2, -lh / 2, lw, lh);

                g2d.setColor(new Color(color.getRed() / 2, color.getGreen() / 2, color.getBlue() / 2, alpha));
                g2d.drawLine(-lw / 2, 0, lw / 2, 0);
                g2d.setTransform(savedTransform);
                break;
            }
        }
    }

    private void drawSwordShield(Graphics2D g2d, int cx, int cy, int radius, double angle, int alpha) {
        AffineTransform old = g2d.getTransform();
        g2d.translate(cx, cy);
        g2d.rotate(angle * 7.5); // 快速旋转
        
        // 绘制保护剑圈与护盾气浪
        g2d.setColor(new Color(130, 210, 255, (int)(alpha * 0.22)));
        g2d.setStroke(STROKE_4);
        g2d.drawOval(-radius, -radius, radius * 2, radius * 2);
        
        g2d.setColor(new Color(255, 255, 255, (int)(alpha * 0.15)));
        g2d.setStroke(STROKE_1_5);
        g2d.drawOval(-radius + 8, -radius + 8, (radius - 8) * 2, (radius - 8) * 2);
        
        // 绘制周身 6 柄高速旋转的剑影
        for (int i = 0; i < 6; i++) {
            AffineTransform oldSword = g2d.getTransform();
            g2d.rotate(i * Math.PI / 3.0);
            
            // 剑刃残影
            g2d.setColor(new Color(130, 210, 255, (int)(alpha * 0.75)));
            g2d.setStroke(STROKE_2_5);
            g2d.drawLine(20, 0, radius, 0);
            
            // 剑身核心高亮
            g2d.setColor(Color.WHITE);
            g2d.setStroke(STROKE_1);
            g2d.drawLine(25, 0, radius - 3, 0);
            
            // 剑格
            g2d.setColor(new Color(218, 165, 32, (int)(alpha * 0.8))); // 金色剑格
            g2d.setStroke(STROKE_3);
            g2d.drawLine(25, -4, 25, 4);
            
            g2d.setTransform(oldSword);
        }
        
        g2d.setTransform(old);
    }
}
