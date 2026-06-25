package src;

import java.awt.Color;
import java.awt.BasicStroke;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;

public class Dummy {
    private static final BasicStroke WARNING_RING_STROKE = new BasicStroke(2.0f);
    private static final BasicStroke SWEEP_WAVE_STROKE = new BasicStroke(4.0f);
    private static final Font WARNING_FONT = new Font("SimHei", Font.BOLD, 22);
    private static final Font BROKEN_FONT = new Font("SimHei", Font.BOLD, 14);
    private static final Color SWEEP_WAVE_COLOR = new Color(255, 50, 50, 160);
    private static final Color FALLBACK_BODY_COLOR = new Color(139, 90, 43);
    private static final Color HP_BAR_COLOR = new Color(230, 50, 50);
    private static final Color HP_BAR_STUNNED_COLOR = new Color(255, 140, 0);

    public double x, y;
    public int width = 120; // 配合图片比例
    public int height = 180;
    
    public int hp = 100;
    public int maxHp = 100;
    
    // 受击晃动效果
    public int shakeTime = 0;
    public double shakeOffset = 0;

    // 受击击退物理
    public double knockbackVx = 0;
    public double knockbackX = 0;
    public int flashTimer = 0; // 受击红闪倒计时
    
    // 反击与眩晕机制
    public boolean isStunned = false;
    public int stunTimer = 0;
    private double stunAnimAngle = 0; // 眩晕星星旋转动画

    public int counterAttackCooldown = 180; // 3秒反击一次 (180帧)
    public int warningTimer = 0; // 蓄力预警倒计时
    public int strikeTimer = 0; // 横扫攻击持续帧
    private int respawnTimer = 0;
    private double counterAttackAngle = 0;

    // 练功强度档位：演武(默认) / 精铁(高血量快反击) / 静止(不反击，纯输出测试)
    public static final int MODE_TRAINING = 0;
    public static final int MODE_IRON = 1;
    public static final int MODE_STILL = 2;
    private int mode = MODE_TRAINING;
    private int counterCooldownMax = 240;
    private int warningDuration = 30;

    protected BufferedImage image;
    protected int contactDamage = 0; // >0 时横扫命中玩家造成的气血伤害（木桩=0；BOSS 子类>0）
    protected final World world;
    private final Rectangle hurtbox = new Rectangle();

    public Dummy(double x, double y, World world) {
        this.x = x;
        this.y = y;
        this.world = world;
        // 加载木桩图片并预缩放，避免每帧从1024x1024原图实时缩放
        this.image = ImageUtils.loadAndCleanImage("assets/dummy.png", width, height);
    }

    public Rectangle getHurtbox() {
        // 返回木桩受击盒，稍微向中心收缩，提高判断精度；包含击退位移
        hurtbox.setBounds((int) (x + knockbackX) + 30, (int) y, width - 60, height);
        return hurtbox;
    }

    public void applyKnockback(double force, boolean fromRight) {
        // 让木桩保持原位不移动 (Keep the dummy stationary per user request)
        knockbackVx = 0;
    }

    // 含击退位移的有效中心X：所有围绕木桩的距离判定与地面特效都应使用它，
    // 否则木桩被击退后判定/红圈仍停留在原位
    public double getCenterX() {
        return x + knockbackX + width / 2.0;
    }

    public int getMode() {
        return mode;
    }

    // 切换练功强度档位并满状态重置
    public void setMode(int newMode) {
        this.mode = newMode;
        switch (newMode) {
            case MODE_IRON:
                maxHp = 300;
                counterCooldownMax = 180; // 3秒一轮反击
                warningDuration = 22;     // 更短的预警窗口
                break;
            case MODE_STILL:
                maxHp = 100;
                counterCooldownMax = Integer.MAX_VALUE;
                warningDuration = 30;
                break;
            case MODE_TRAINING:
            default:
                maxHp = 100;
                counterCooldownMax = 240;
                warningDuration = 30;
                break;
        }
        hp = maxHp;
        isStunned = false;
        stunTimer = 0;
        warningTimer = 0;
        strikeTimer = 0;
        respawnTimer = 0;
        counterAttackCooldown = Math.min(180, counterCooldownMax);
    }

    public void takeDamage(int amount) {
        // 如果处于眩晕气绝状态，伤害翻倍！
        if (isStunned) {
            amount *= 2;
        }

        // 演武靶（静止档）：常驻不破碎的纯测试目标——照常记录伤害(出伤害数字/DPS)、
        // 播放受击音效与晃动反馈，但不扣血、不进入破碎+复活循环，便于连续击打测试
        // 各种武功效果，不被破碎/复活打断。(v2 测试关卡优化)
        if (mode == MODE_STILL) {
            world.addDamage(amount);
            SoundManager.playSound("hit");
            shakeTime = Math.min(32, 14 + amount / 2);
            return;
        }

        boolean wasAlive = hp > 0;
        hp -= amount;
        if (hp < 0) hp = 0;

        world.addDamage(amount);

        SoundManager.playSound("hit"); // 受击音效

        // 触发晃动与红闪。木桩固定不位移，改用"摆幅随伤害分级"表现重击份量：
        // 轻击小幅晃、重击/觉醒大幅摆，给打击以重量感（上限32避免过界）。
        shakeTime = Math.min(32, 14 + amount / 2);
        flashTimer = 6;

        // 血量首次归零时才启动复活倒计时；破碎期间继续被打不应反复重置倒计时
        if (wasAlive && hp == 0) {
            isStunned = false;
            stunTimer = 0;
            warningTimer = 0;
            strikeTimer = 0;
            respawnTimer = 72; // 约1.2秒后复活
            // 木桩击碎时生成墨汁溅射
            for (int i = 0; i < 3; i++) {
                world.spawnParticle(Particle.createInkSplash(x + width / 2 + (Math.random() - 0.5) * 40, GamePanel.GROUND_Y));
            }
        }
    }

    public void update(Player player, GamePanel gp) {
        // 1. 眩晕状态更新
        if (isStunned) {
            stunTimer--;
            stunAnimAngle += 0.12; // 旋转星星
            if (stunTimer % 45 == 0) { // 每45帧播放一次眩晕音效
                SoundManager.playSound("stun");
            }
            if (stunTimer <= 0) {
                isStunned = false;
            }
        }

        // 2. 击退物理计算
        if (Math.abs(knockbackVx) > 0.1) {
            knockbackX += knockbackVx;
            knockbackVx *= 0.88;
            // 边界限制：木桩击退后不可贴边
            double minX = 50;
            double maxX = GamePanel.WIDTH - width - 50;
            if (x + knockbackX < minX) { knockbackX = minX - x; knockbackVx = 0; }
            if (x + knockbackX > maxX) { knockbackX = maxX - x; knockbackVx = 0; }
        } else {
            knockbackVx = 0;
        }

        // 3. 物理晃动计算（简谐运动衰减）
        if (shakeTime > 0) {
            shakeOffset = Math.sin(shakeTime * 1.8) * (shakeTime * 1.0);
            shakeTime--;
        } else {
            shakeOffset = 0;
        }

        // 4. 受击红闪递减
        if (flashTimer > 0) flashTimer--;

        // 如果已经破碎死亡，取消一切反击，并用帧计时复活，避免额外线程。
        if (hp <= 0) {
            if (respawnTimer > 0) {
                respawnTimer--;
                if (respawnTimer <= 0) {
                    hp = maxHp;
                }
            }
            return;
        }

        // 3. 反击计时逻辑 (只有在未眩晕时才计时；静止档不反击)
        if (!isStunned && mode != MODE_STILL) {
            counterAttackCooldown--;
            if (counterAttackCooldown <= 0) {
                warningTimer = warningDuration; // 开启危险警告
                counterAttackCooldown = counterCooldownMax; // 重置冷却
                // 声音telegraph：与红圈构成音画双通道，专注输出时也能靠听觉反应
                SoundManager.playSound("warning");
            }
        }

        // 警告状态中
        if (warningTimer > 0) {
            warningTimer--;
            if (warningTimer == 0) {
                strikeTimer = 12; // 启动攻击横扫 (持续12帧)
                counterAttackAngle = 0;
            }
        }

        // 攻击中
        if (strikeTimer > 0) {
            strikeTimer--;
            counterAttackAngle += Math.PI / 6.0;

            // 在特定帧进行范围打击碰撞判定
            if (strikeTimer == 8) {
                triggerSweepStrike(player, gp);
            }
        }
    }

    private void triggerSweepStrike(Player player, GamePanel gp) {
        double dummyCx = getCenterX();
        double dummyCy = y + height - 20;
        double playerCx = player.x + player.width / 2;
        double playerCy = player.y + player.height - 20;

        double dist = Math.hypot(dummyCx - playerCx, dummyCy - playerCy);

        // 如果玩家在反击横扫半径内 (150像素)，且在地面上 (空中轻功可以躲过反击！)
        if (dist < 150 && player.y + player.height >= GamePanel.GROUND_Y - 10) {
            if (player.isInvincible()) {
                double px = player.x + player.width / 2;
                double py = player.y + player.height / 2;
                world.spawnParticle(Particle.createSpecialText(px - 22, py - 45, "闪避!", Color.CYAN));
                return;
            }
            // 检测玩家是否正好处于防反判定（SKILL2 并且出招前段 15 帧内）
            if (player.state == Player.State.SKILL2 && player.attackTimer < 16) {
                triggerParry(player, gp);
            } else {
                triggerPlayerHit(player, gp);
            }
        }
    }

    // 完美招架 (Parry Success!)
    private void triggerParry(Player player, GamePanel gp) {
        this.warningTimer = 0;
        this.strikeTimer = 0;

        // 完美招架成功回调玩家资源系统
        player.onParrySuccess();

        // 剑影反弹伤害：先结算反弹再进入气绝，否则反弹会吃到眩晕的双倍加成
        boolean isAwakened = player.isAwakened();
        int reflectDmg = isAwakened ? 45 : 30;
        takeDamage(reflectDmg);

        // 反弹未击碎木桩时，木桩进入气绝眩晕
        if (hp > 0) {
            this.isStunned = true;
            this.stunTimer = 150; // 气绝眩晕2.5秒
        }
        this.shakeTime = 30; // 木桩长震动（覆盖 takeDamage 设置的短震动）

        SoundManager.playSound("parry"); // 完美招架金属碰撞声
        SoundManager.playSound("parry_boom"); // 完美招架震爆低音
        world.triggerFlash(190); // 触发全屏白闪

        double px = player.x + player.width / 2;
        double py = player.y + player.height / 2;
        double dx = x + width / 2;
        
        // 浮动汉字特效
        world.spawnParticle(Particle.createSpecialText(px - 30, py - 40, "招架成功!", new Color(255, 215, 0)));
        world.spawnParticle(Particle.createSpecialText(dx - 20, y - 45, "气绝!", Color.ORANGE));
        world.spawnParticle(Particle.createSpecialText(dx - 30, y - 75, "剑影反弹: " + reflectDmg + "!", Color.YELLOW));

        // 密集金黄色招架火花
        double hitX = (px + dx) / 2;
        double hitY = y + height - 50;
        for (int i = 0; i < 15; i++) {
            world.spawnParticle(Particle.createSpark(hitX, hitY));
        }

        world.triggerScreenShake(12);
        world.triggerHitStop(5);
        world.triggerSlowMo(8); // 完美招架高光：冻结后接一段半速，让"格挡气绝"看得清、够爽
    }

    // 玩家被击中 (Player Hurt)
    private void triggerPlayerHit(Player player, GamePanel gp) {
        boolean hitFromLeft = (player.x + player.width / 2 < x + width / 2);
        double px = player.x + player.width / 2;
        double py = player.y + player.height / 2;

        // BOSS 接触伤害：木桩 contactDamage=0 不掉血；BOSS>0 才扣玩家气血
        if (contactDamage > 0) player.takePlayerDamage(contactDamage);

        if (player.isBerserk) {
            // 霸体状态：不受击退，不进受击硬直，连击不中断，但有受击表现
            player.onHurt();
            world.spawnParticle(Particle.createSpecialText(px - 20, py - 40, "霸体!", Color.ORANGE));
            for (int i = 0; i < 4; i++) {
                world.spawnParticle(Particle.createSpark(px, py));
            }
            SoundManager.playSound("hit");
            world.triggerScreenShake(6);
        } else {
            // 击退玩家并打断一切出招（经enterHitstun清空技能取消上下文，受击硬直不可取消）
            player.vx = hitFromLeft ? -10.0 : 10.0;
            player.vy = -6.0; // 被挑空
            player.enterHitstun(22); // 22帧的击退无法操作硬直
            
            player.onHurt(); // 正常状态受击累计怒气

            // Combo 归零
            world.resetCombo();

            world.spawnParticle(Particle.createSpecialText(px - 20, py - 40, "被击中!", Color.RED));
            for (int i = 0; i < 6; i++) {
                world.spawnParticle(Particle.createSpark(px, py));
            }

            world.triggerScreenShake(10);
        }
    }

    public void draw(Graphics2D g2d) {
        int drawX = (int) (x + knockbackX + shakeOffset);
        int drawY = (int) y;

        // 1. 绘制反击警告地圈 (Red Warning Ring)
        if (warningTimer > 0 && hp > 0) {
            double percent = 1.0 - (double) warningTimer / warningDuration;
            g2d.setColor(new Color(255, 0, 0, (int) (percent * 140)));
            int circleR = (int) (percent * 150);
            int cx = (int) getCenterX();
            int cy = GamePanel.GROUND_Y;
            g2d.setStroke(WARNING_RING_STROKE);
            g2d.drawOval(cx - circleR, cy - circleR / 4, circleR * 2, circleR / 2);

            // 闪烁的红字 "危"
            if (warningTimer % 10 < 5) {
                g2d.setColor(Color.RED);
                g2d.setFont(WARNING_FONT);
                g2d.drawString("危!", (int) x + width / 2 - 10 + (int)shakeOffset, (int) y - 35);
            }
        }

        // 2. 绘制反击横扫气浪 (Sweep Wave)
        if (strikeTimer > 0 && hp > 0) {
            g2d.setColor(SWEEP_WAVE_COLOR);
            g2d.setStroke(SWEEP_WAVE_STROKE);
            int cx = (int) getCenterX();
            int cy = GamePanel.GROUND_Y - 10;
            int sweepR = 150;
            g2d.drawArc(cx - sweepR, cy - sweepR / 4, sweepR * 2, sweepR / 2, 0, 360);
        }

        // 3. 绘制主体图片
        if (image != null) {
            g2d.drawImage(image, drawX, drawY, width, height, null);
            
        } else {
            g2d.setColor(FALLBACK_BODY_COLOR);
            g2d.fillRect(drawX + 30, drawY, width - 60, height);
        }

        // 3.5 受击红闪覆盖层已根据用户需求移除

        // 4. 绘制眩晕金星 (Stun Stars)
        if (isStunned && hp > 0) {
            g2d.setColor(Color.YELLOW);
            int starRadius = 25;
            int starCenterX = (int) x + width / 2 + (int)shakeOffset;
            int starCenterY = (int) y - 35;
            
            for (int i = 0; i < 3; i++) {
                double starAngle = stunAnimAngle + (i * Math.PI * 2.0 / 3.0);
                int sx = starCenterX + (int) (Math.cos(starAngle) * starRadius);
                int sy = starCenterY + (int) (Math.sin(starAngle) * (starRadius * 0.35));
                g2d.fillOval(sx - 3, sy - 3, 6, 6);
            }
        }

        // 5. 绘制血条
        if (hp > 0) {
            int barW = 80;
            int barH = 6;
            int barX = (int) x + (width - barW) / 2 + (int)shakeOffset;
            int barY = (int) y - 20;

            g2d.setColor(Color.DARK_GRAY);
            g2d.fillRect(barX, barY, barW, barH);
            
            double hpPercent = (double) hp / maxHp;
            g2d.setColor(isStunned ? HP_BAR_STUNNED_COLOR : HP_BAR_COLOR); // 眩晕时血条为橙色
            g2d.fillRect(barX, barY, (int) (barW * hpPercent), barH);
            
            g2d.setColor(Color.BLACK);
            g2d.drawRect(barX - 1, barY - 1, barW + 1, barH + 1);
        } else {
            g2d.setColor(Color.RED);
            g2d.setFont(BROKEN_FONT);
            g2d.drawString("已击碎", (int) (x + knockbackX) + width/2 - 20 + (int)shakeOffset, (int) y - 15);
        }
    }
}
