package src;

import java.awt.Color;
import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class Player {
    private static final BasicStroke SWORD_TRAIL_STROKE = new BasicStroke(5.0f);
    private static final BasicStroke SWORD_GUARD_STROKE = new BasicStroke(7.0f);
    private static final BasicStroke SWORD_GUARD_AWAKENED_STROKE = new BasicStroke(9.0f);
    private static final BasicStroke SWORD_BLADE_STROKE = new BasicStroke(5.5f);
    private static final BasicStroke SWORD_BLADE_AWAKENED_STROKE = new BasicStroke(7.5f);
    private static final BasicStroke SWORD_HIGHLIGHT_STROKE = new BasicStroke(2.2f);
    private static final BasicStroke SWORD_AURA_STROKE = new BasicStroke(5.0f);
    private static final Color SWORD_HANDLE_COLOR = new Color(140, 20, 20); // Crimson handle
    private static final Color SWORD_GUARD_COLOR = new Color(180, 150, 90); // Antique bronze
    private static final Color SWORD_BLADE_AWAKENED_COLOR = new Color(30, 30, 35); // Ink-black blade
    private static final Color SWORD_BLADE_COLOR = new Color(200, 200, 205); // Silver-steel blade
    private static final Color FALLBACK_BODY_COLOR = new Color(40, 180, 100);
    private static final Color SHEATH_BODY_COLOR = new Color(45, 35, 30);
    private static final Color SHEATH_METAL_COLOR = new Color(218, 165, 32);
    private static final Color SHEATH_WRAP_COLOR = new Color(150, 20, 20);
    private static final Color SWORD_AURA_AWAKENED_COLOR = new Color(20, 20, 25, 130);
    private static final Color SWORD_AURA_COLOR = new Color(80, 80, 85, 75);
    public static final int SKILL3_TOTAL_STRIKES = 14;
    public static final int SKILL3_STRIKE_INTERVAL = 10;
    public static final int SKILL3_FINISH_FRAME = SKILL3_TOTAL_STRIKES * SKILL3_STRIKE_INTERVAL + 8;
    private static final double SKILL1_CAST_RANGE = 180.0;
    private static final double SKILL2_CAST_RANGE = 240.0;
    private static final double SKILL3_CAST_RANGE = 380.0;
    private static final double SKILL4_CAST_RANGE = 300.0;
    private static final double SKILL5_CAST_RANGE = 380.0;
    private static final double SKILL8_CAST_RANGE = 200.0; // 剑罡·崩：中近距震爆
    // 沧海横流使用手绘大图，底部墨痕容易压进HUD，按阶段抬高纯视觉锚点。
    private static final double SKILL1_START_VISUAL_OFFSET_Y = -14.0;
    private static final double SKILL1_HIT_VISUAL_OFFSET_Y = -28.0;
    private static final double SKILL1_RECOVER_VISUAL_OFFSET_Y = -18.0;
    private static final double DODGE_CAST_RANGE = 280.0;
    private static final double DODGE_SIDE_GAP = 95.0;
    private static final int DODGE_DURATION = 14;
    private static final int DODGE_INVINCIBLE_FRAMES = 18;
    private static final int DODGE_RECOVERY_FRAMES = 4;
    private static final int DODGE_CD_MAX = 22;
    private static final int INPUT_BUFFER_FRAMES = 10; // 点按输入缓冲窗口
    private static final int SKILL1_CHAIN_BUFFER_FRAMES = 24; // J 连段预输入窗口
    private static final int CAST_HUD_FLASH_FRAMES = 18; // 技能槽释放高亮帧数
    // 御剑诀：蓄力起始帧/出剑间隔/柄数/飞行帧数
    private static final int SKILL5_FIRST_SWORD_FRAME = 20;
    private static final int SKILL5_SWORD_INTERVAL = 6;
    private static final int SKILL5_SWORD_COUNT = 6;
    private static final int SKILL5_FLIGHT_FRAMES = 18;

    public enum State {
        IDLE, RUN, SKILL1, SKILL2, SKILL3, SKILL4, SKILL5, SKILL6, SKILL7, SKILL8, DODGE, RECOVER
    }

    // 帧驱动技能时间线配置：将打击帧、结束帧、收招硬直集中管理
    private static final java.util.Map<State, SkillTimeline> TIMELINES = new java.util.EnumMap<>(State.class);
    static {
        // 沧海横流：收招15帧，最后8帧可取消转入下一技能
        SkillTimeline t1 = new SkillTimeline(20, 15, 8);
        t1.addEvent(7, "hit");
        TIMELINES.put(State.SKILL1, t1);

        // 太极化万物：动作减慢为50帧以提升视觉残留效果，收招18帧，最后10帧可取消
        SkillTimeline t2 = new SkillTimeline(50, 18, 10);
        t2.addEvent(16, "hit");
        TIMELINES.put(State.SKILL2, t2);

        // 剑罡·崩（转）：24帧总长，命中第8帧，收招12帧，末6帧可取消
        SkillTimeline t8 = new SkillTimeline(24, 12, 6);
        t8.addEvent(8, "hit");
        TIMELINES.put(State.SKILL8, t8);
    }

    private static double getSkill1VisualOffsetY(int timer) {
        if (timer <= 6) {
            return SKILL1_START_VISUAL_OFFSET_Y;
        }
        if (timer <= 15) {
            return SKILL1_HIT_VISUAL_OFFSET_Y;
        }
        return SKILL1_RECOVER_VISUAL_OFFSET_Y;
    }

    public State state = State.IDLE;
    public double x = 150, y = 100;
    public double vx = 0, vy = 0;
    
    // 基础物理常量
    public final double GRAVITY = 0.6;
    public final double WALK_SPEED = 4.0;
    public final double JUMP_FORCE = -14.0;
    
    public int width = 120;
    public int height = 120;
    public boolean facingRight = true;
    public boolean onGround = false;

    // 2.5D 纵深移动：玩家脚下的地面线 depthY 在 [DEPTH_TOP, DEPTH_BOTTOM] 间上下走。
    // 越靠上(远)越小，营造 2.5D 纵深感。DEPTH_BOTTOM 对齐原地面 GROUND_Y(最近、原尺寸)。
    public static final int DEPTH_BOTTOM = GamePanel.GROUND_Y;      // 最近(画面下沿)，scale=1.0
    public static final int DEPTH_TOP = GamePanel.GROUND_Y - 70;    // 最远(画面上方)，scale=DEPTH_SCALE_FAR
    public static final double DEPTH_SCALE_FAR = 0.78;             // 最远端缩放
    public final double DEPTH_SPEED = 2.6;                          // 上下移动速度(像素/帧)
    public double depthY = DEPTH_BOTTOM;                            // 当前脚下地面线

    // 内力机制
    public int qi = 100;
    public final int MAX_QI = 100;

    // 玩家气血（v5：仅 BOSS 关卡会受到伤害；力竭即原地满血重整，不做 game over）
    public int hp = 100;
    public int maxHp = 100;

    // 剑意机制
    public int swordIntent = 0;
    public final int MAX_SWORD_INTENT = 100;

    // 怒气与狂战机制 (裴渊专属)
    public int rage = 0;
    public final int MAX_RAGE = 100;
    public boolean isBerserk = false;
    public int berserkTimer = 0;

    // 多角色定义
    private Fighter swordsmanFighter;
    private Fighter saberFighter;

    // 输入响应
    public boolean keyLeft = false;
    public boolean keyRight = false;
    public boolean keyUp = false;    // 2.5D 纵深：向远处(上)走
    public boolean keyDown = false;  // 2.5D 纵深：向近处(下)走
    public boolean keyJump = false;
    public boolean keySkill1 = false;
    public boolean keySkill2 = false;
    public boolean keySkill3 = false;
    public boolean keySkill4 = false;
    public boolean keySkill5 = false;
    public boolean keySkill6 = false; // H
    public boolean keySkill7 = false; // O
    public boolean keySkill8 = false; // P 剑罡·崩
    public boolean keyDodgeLeft = false;
    public boolean keyDodgeRight = false;

    // 输入缓冲：招式/硬直中的点按记下来，回到可施放状态自动释放（设计文档4.1）
    private int bufferedAction = 0; // 0无 1-5对应技能 6/7闪身 8技能6 9技能7
    private int bufferTimer = 0;

    // 冷却时间机制 (以帧为单位，60帧 = 1秒)
    // 技能冷却已迁入各 Skill.cd（见 moveset）；仅闪身的冷却仍是独立字段。
    public int dodgeCD = 0;
    public static final int SKILL2_CD_MAX = 240; // 4秒
    public static final int SKILL3_CD_MAX = 600; // 10秒
    public static final int SKILL4_CD_MAX = 360; // 6秒
    public static final int SKILL5_CD_MAX = 360; // 6秒
    public static final int SKILL8_CD_MAX = 180; // 3秒（剑罡·崩）

    // 冷却就绪闪光已迁入各 Skill.readyFlash（HUD 与 GamePanel 通过 moveset 读写）。

    // 施放失败提示节流：同一窗口内重复施放失败只刷新一次提示，避免飘字重影堆叠成糊
    private int hintCooldown = 0;
    // 内力不足时内力条红色描边闪烁计时（HUD 读取）
    public int qiFlash = 0;
    // 招式名飘字节流：快速连段时同位飘字不再叠加成糊，窗口内只保留最新一条
    private int castLabelCooldown = 0;
    private String lastCastLabelText = "";

    // HUD 最近释放技能提示：GamePanel 用它点亮对应技能槽，避免快速连招时只靠飘字识别。
    public String lastCastSkillId = "";
    public int lastCastTimer = 0;

    // 御剑诀飞剑落点结算队列：粒子只负责视觉，命中由本时间线在落地帧结算。
    // （hit-stop期间粒子仍在更新而本计时暂停，落点结算可能晚于视觉1-5帧，可接受）
    private final int[] rainSwordLandTimer = new int[32];
    private final double[] rainSwordLandX = new double[32];
    private final double[] rainSwordLandY = new double[32];
    private final int[] rainSwordDamage = new int[32];

    // 技能计时与蓄力位置
    public int attackTimer = 0;
    
    // 技能三飞影连击前的原始位置
    private double originalX = 150;
    private double originalY = 100;
    private boolean originalFacingRight = true;
    private int skill3StrikeIndex = 0;
    private double dodgeStartX = 150;
    private double dodgeStartY = 100;
    private double dodgeTargetX = 150;
    private double dodgeTargetY = 100;
    private boolean dodgeTargetFacingRight = true;
    private int invincibleTimer = 0;
    private State lastSkillState = State.IDLE; // 记录进入RECOVER之前的技能类型，用于取消窗口判断

    // 剑尖世界坐标追踪（用于剑气拖尾）
    private double prevTipX = 0, prevTipY = 0;
    private double currTipX = 0, currTipY = 0;
    private boolean tipValid = false;

    private int frameCounter = 0; // 通用帧计数器，用于觉醒气焰等周期性生成

    private BufferedImage image;
    private BufferedImage whiteShadowFrame;
    private BufferedImage[] skill1Frames;
    private BufferedImage[] skill2Frames;
    private BufferedImage[] skill3Frames;
    public BufferedImage[] skill4Frames; // public 便于无头测试（切图是否带方框边框）
    private BufferedImage[] skill5Frames;
    private BufferedImage[] skill1ChainFrames;
    private BufferedImage[] skill6Frames;
    private BufferedImage[] skill7Frames;
    private BufferedImage[] runFrames;
    private World world; // 引用主面板，以便于生成粒子和屏幕抖动
    private double runTimer = 0;
    private int skill3ActionType = 0; // 飞影斩动作类型: 0 = 横扫, 1 = 斜劈, 2 = 下砸
    private int skill1Stage = 1; // 三叠浪阶段 (1..3)
    private boolean pendingSkill1Chain = false;
    private int pendingSkill1ChainTimer = 0;
    private int chainWindowTimer = 0; // 连击续接计时器
    private int currentCancelWindowFrames = 0; // 当前收招取消窗口帧数
    private int currentRecoveryFrames = 0; // 当前收招总帧数
    private Particle comboDamageTextParticle = null; // 聚合伤害飘字粒子引用
    private int aggregatedDamage = 0; // 累计伤害值
    private int skill3MaxStrikes = 14; // 飞影斩当前最大打击段数
    private int skill5MaxSwords = 6; // 御剑诀当前最大飞剑数
    private int dustSpawnCooldown = 0;
    private final Rectangle skillHitbox = new Rectangle();

    // 连击招式套路状态与历史
    public boolean sancaiMatched = false;
    public boolean yingshaMatched = false;
    public boolean guizongMatched = false;
    
    public static class HitRecord {
        public String skillName;
        public long frameTime;
        public HitRecord(String skillName, long frameTime) {
            this.skillName = skillName;
            this.frameTime = frameTime;
        }
    }
    public final List<HitRecord> hitHistory = new ArrayList<>();

    // 残影结构与历史记录
    private static class ShadowFrame {
        double x, y;
        double tiltAngle;
        boolean facingRight;
        double scaleX, scaleY;
        double bobY;
        double swordAngle; // 残影的武器角度也要保留！
        boolean isAwakened; // 残影是否是觉醒大剑
        boolean isOnBack;   // 残影武器是否在背上（收鞘）
        float alpha;
        double runTimerVal;
        State state;
        int attackTimerVal;
        int skill3ActionType; // 残影记录当时的武功动作类型
        float decayRate = -1f;
    }
    private List<ShadowFrame> shadowHistory = new ArrayList<>();

    // —— 数据驱动 moveset（多角色抽取，见 docs/multi-character-architecture.md）——
    // 当前作为「招式注册表」：isComboChapterActive 已改读它；输入/HUD/状态机的迁移见步骤②③。
    public Moveset moveset;
    public Fighter fighter;
    public SpriteSet spriteSet;
    private Skill activeSkill; // 当前正在施放的招式；时间线技能的命中经其 effect 派发（③ 状态机数据驱动）

    public Player(World world) {
        this.world = world;
        // 加载角色图片并进行统一的对齐与裁剪，使其尺寸与动作帧完美一致
        this.image = loadAndCropSingleFrame("assets/hero.png");
        this.whiteShadowFrame = loadAndCropSingleFrame("assets/hero_white_shadow.png");
        
        // 加载并切分所有武功的帧动画
        this.skill1Frames = loadAndSliceSkillSheet("assets/hero_skill1_sheet.png", 1); // 2x2 网格，第2帧在左下角
        this.skill2Frames = loadAndSliceSkillSheet("assets/hero_skill2_sheet.png", 0); // 1x3 标准横向排布
        this.skill3Frames = loadAndSliceSkillSheet("assets/hero_skill3_sheet.png", 3); // 3x3 网格，包含 3 组连击动作
        this.skill4Frames = loadAndSliceSkillSheet("assets/hero_skill4_sheet.png", 0); // 1x3 水平
        // bugfix: 该 sheet 每帧画了一圈黑色面板边框，泛洪去白底去不掉黑框 → 渲染时角色周围出现方框。
        // 切图后清掉最外圈一圈像素，剥离面板边框。
        for (int i = 0; i < skill4Frames.length; i++) skill4Frames[i] = stripPanelBorder(skill4Frames[i]);
        this.skill5Frames = loadAndSliceSkillSheet("assets/hero_skill5_sheet.png", 0); // 1x3 水平
        
        // 加载新增连招及技能的 Sprite Sheets (均为 3x3 等分网格)
        this.skill1ChainFrames = loadAndSliceSkillSheet("assets/hero_skill1_chain_sheet.png", 3);
        this.skill6Frames = loadAndSliceSkillSheet("assets/hero_skill6_sheet.png", 3);
        this.skill7Frames = loadAndSliceSkillSheet("assets/hero_skill7_sheet.png", 3);
        
        // 加载并切分跑动动作帧
        this.runFrames = loadAndSliceRunSheet("assets/hero_run_sheet.png");

        // 构建剑客与刀客的数据驱动 moveset
        buildSwordsmanFighter();
        buildSaberFighter();

        // 默认初始化为墨衣剑客
        switchToSwordsman();
    }

    /**
     * 把现有剑客的 8 招描述成数据（Moveset），并打包成一个 Fighter。
     * 步骤①：当前仅作注册表 + 章法来源（isComboChapterActive 已改读）；
     * 后续步骤②③将把输入/HUD/状态机也改为读它（行为保持）。
     */
    private void buildSwordsmanFighter() {
        spriteSet = new SpriteSet();
        spriteSet.baseImage = this.image;
        spriteSet.whiteShadowFrame = this.whiteShadowFrame;
        spriteSet.runFrames = runFrames;
        spriteSet.skillFrames.put("skill1chain", skill1ChainFrames);
        spriteSet.skillFrames.put("skill2", skill2Frames);
        spriteSet.skillFrames.put("skill3", skill3Frames);
        spriteSet.skillFrames.put("skill4", skill4Frames);
        spriteSet.skillFrames.put("skill5", skill5Frames);
        spriteSet.skillFrames.put("skill6", skill6Frames);
        spriteSet.skillFrames.put("skill7", skill7Frames);

        moveset = new Moveset();
        moveset.resources = ResourceModel.swordsman();
        moveset.add(new Skill("J", "三叠浪", KeyEvent.VK_J, "起").withKeyLabel("J")
                .reach(SKILL1_CAST_RANGE, true).withSheet("skill1chain").withTags("J1", "J2", "J3"));
        moveset.add(new Skill("K", "太极阵", KeyEvent.VK_K, "转").withKeyLabel("K")
                .cost(20, 0).cooldown(SKILL2_CD_MAX).reach(SKILL2_CAST_RANGE, false).withSheet("skill2").withTags("K", "K_PARRY")
                .withEffect((p, d, w, awk) -> performSkill2(d, awk)));
        moveset.add(new Skill("L", "飞影斩", KeyEvent.VK_L, "合").withKeyLabel("L")
                .cost(80, 0).cooldown(SKILL3_CD_MAX).reach(SKILL3_CAST_RANGE, false).withSheet("skill3").withTags("L"));
        moveset.add(new Skill("I", "墨影瞬", KeyEvent.VK_I, "转").withKeyLabel("I")
                .cost(40, 0).cooldown(SKILL4_CD_MAX).reach(SKILL4_CAST_RANGE, false).withSheet("skill4").withTags("I"));
        moveset.add(new Skill("U", "御剑诀", KeyEvent.VK_U, "转").withKeyLabel("U")
                .cost(40, 0).cooldown(SKILL5_CD_MAX).reach(SKILL5_CAST_RANGE, false).withSheet("skill5").withTags("U"));
        moveset.add(new Skill("H", "踏雪步", KeyEvent.VK_H, "承").withKeyLabel("H")
                .cost(10, 0).reach(240, false).withSheet("skill6").withTags("H"));
        moveset.add(new Skill("O", "归宗奥", KeyEvent.VK_O, "合").withKeyLabel("O")
                .reach(220, false).withSheet("skill7").withTags("O"));
        moveset.add(new Skill("P", "剑罡崩", KeyEvent.VK_P, "转").withKeyLabel("P")
                .cost(15, 0).cooldown(SKILL8_CD_MAX).reach(SKILL8_CAST_RANGE, false).withSheet("skill2").withTags("P")
                .withEffect((p, d, w, awk) -> performSkill8(d, awk)));

        swordsmanFighter = new Fighter("swordsman", "墨衣剑客", 120, 120);
        swordsmanFighter.sprites = spriteSet;
        swordsmanFighter.moveset = moveset;
    }

    private void buildSaberFighter() {
        if (saberFighter != null) {
            return;
        }

        int oldW = this.width;
        int oldH = this.height;
        this.width = 140;
        this.height = 140;

        SpriteSet saberSprites = new SpriteSet();
        saberSprites.baseImage = loadAndCropSingleFrame("assets/hero2_base.png");
        saberSprites.whiteShadowFrame = makeWhiteShadow(saberSprites.baseImage);
        saberSprites.runFrames = loadAndSliceRunSheet3X2("assets/hero2_run_sheet.png");
        
        BufferedImage[] pishan = loadAndSliceSkillSheet("assets/hero2_skill_pishan_sheet.png", 3); // 3x3 网格
        BufferedImage[] bengdao = loadAndSliceSkillSheet("assets/hero2_skill_bengdao_sheet.png", 0); // 1x3 网格
        BufferedImage[] battou = loadAndSliceSkillSheet("assets/hero2_skill_battou_sheet.png", 6); // 3x2 网格（实际 3 行 × 2 列）
        BufferedImage[] liedi = loadAndSliceSkillSheet("assets/hero2_skill_liedi_sheet.png", 6); // 3x2 网格（实际 3 行 × 2 列）
        BufferedImage[] nianbu = loadAndSliceSkillSheet("assets/hero2_skill_nianbu_sheet.png", 0); // 1x3 网格
        BufferedImage[] tieshan = loadAndSliceSkillSheet("assets/hero2_skill_tieshan_sheet.png", 2); // 2x2 网格 (0, 1, 3帧)

        saberSprites.skillFrames.put("pishan", pishan);
        saberSprites.skillFrames.put("bengdao", bengdao);
        saberSprites.skillFrames.put("battou", battou);
        saberSprites.skillFrames.put("liedi", liedi);
        saberSprites.skillFrames.put("nianbu", nianbu);
        saberSprites.skillFrames.put("tieshan", tieshan);

        this.width = oldW;
        this.height = oldH;

        Moveset saberMoveset = new Moveset();
        saberMoveset.resources = ResourceModel.saber();
        
        saberMoveset.add(new Skill("J", "劈山斩", KeyEvent.VK_J, "起").withKeyLabel("J")
                .reach(170, true).withSheet("pishan").withTags("J1", "J2", "J3"));
        
        saberMoveset.add(new Skill("H", "碾步", KeyEvent.VK_H, "承").withKeyLabel("H")
                .cost(0, 10).reach(240, false).withSheet("nianbu").withTags("H"));
                
        saberMoveset.add(new Skill("K", "铁山式", KeyEvent.VK_K, "转").withKeyLabel("K")
                .cost(0, 15).cooldown(240).reach(200, false).withSheet("tieshan").withTags("K", "K_PARRY")
                .withEffect((p, d, w, awk) -> performSaberSkill2(d, awk)));
        
        saberMoveset.add(new Skill("I", "崩刀", KeyEvent.VK_I, "转").withKeyLabel("I")
                .cost(0, 20).cooldown(180).reach(200, false).withSheet("bengdao").withTags("I"));
        
        saberMoveset.add(new Skill("U", "拔刀·一闪", KeyEvent.VK_U, "转").withKeyLabel("U")
                .cost(0, 25).cooldown(360).reach(320, false).withSheet("battou").withTags("U"));
        
        saberMoveset.add(new Skill("O", "裂地斩", KeyEvent.VK_O, "合").withKeyLabel("O")
                .reach(220, false).withSheet("liedi").withTags("O"));

        saberFighter = new Fighter("saber", "孤刀·裴渊", 140, 140);
        saberFighter.sprites = saberSprites;
        saberFighter.moveset = saberMoveset;
    }

    public void switchToSwordsman() {
        this.fighter = swordsmanFighter;
        this.moveset = swordsmanFighter.moveset;
        this.spriteSet = swordsmanFighter.sprites;

        this.image = spriteSet.baseImage;
        this.whiteShadowFrame = spriteSet.whiteShadowFrame;
        this.runFrames = spriteSet.runFrames;
        
        this.skill1ChainFrames = spriteSet.skill("skill1chain");
        this.skill2Frames = spriteSet.skill("skill2");
        this.skill3Frames = spriteSet.skill("skill3");
        this.skill4Frames = spriteSet.skill("skill4");
        this.skill5Frames = spriteSet.skill("skill5");
        this.skill6Frames = spriteSet.skill("skill6");
        this.skill7Frames = spriteSet.skill("skill7");

        this.width = swordsmanFighter.width;
        this.height = swordsmanFighter.height;
        this.qi = 100;
        this.swordIntent = 0;
        this.isBerserk = false;
        this.rage = 0;
        this.state = State.IDLE;
        this.attackTimer = 0;
        this.vx = 0;
        this.vy = 0;
    }

    public void switchToSaber() {
        this.fighter = saberFighter;
        this.moveset = saberFighter.moveset;
        this.spriteSet = saberFighter.sprites;

        this.image = spriteSet.baseImage;
        this.whiteShadowFrame = spriteSet.whiteShadowFrame;
        this.runFrames = spriteSet.runFrames;
        
        this.skill1ChainFrames = spriteSet.skill("pishan");
        this.skill2Frames = spriteSet.skill("tieshan");
        this.skill3Frames = null; 
        this.skill4Frames = spriteSet.skill("bengdao");
        this.skill5Frames = spriteSet.skill("battou");
        this.skill6Frames = spriteSet.skill("nianbu");
        this.skill7Frames = spriteSet.skill("liedi");

        this.width = saberFighter.width;
        this.height = saberFighter.height;
        this.rage = 0;
        this.isBerserk = false;
        this.qi = 0;
        this.swordIntent = 0;
        this.state = State.IDLE;
        this.attackTimer = 0;
        this.vx = 0;
        this.vy = 0;
    }

    public void switchCharacter() {
        if (state != State.IDLE && state != State.RUN) {
            return;
        }
        
        if ("swordsman".equals(fighter.id)) {
            switchToSaber();
            world.spawnParticle(Particle.createSpecialText(x + width/2 - 40, y - 60, "切换：孤刀 · 裴渊", new Color(230, 60, 60)));
        } else {
            switchToSwordsman();
            world.spawnParticle(Particle.createSpecialText(x + width/2 - 40, y - 60, "切换：墨衣剑客", new Color(130, 220, 255)));
        }
        
        // 粒子爆发效果
        double cx = x + width / 2;
        double cy = y + height / 2;
        for (int i = 0; i < 12; i++) {
            double ang = Math.PI * 2.0 * i / 12.0;
            world.spawnParticle(new Particle(Particle.Type.SPARK, cx, cy,
                    Math.cos(ang) * 5.0, Math.sin(ang) * 5.0 - 1.0, 20, Color.WHITE));
        }
        SoundManager.playSound("ready");
    }

    private BufferedImage makeWhiteShadow(BufferedImage img) {
        if (img == null) return null;
        int w = img.getWidth();
        int h = img.getHeight();
        BufferedImage shadow = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int rgb = img.getRGB(x, y);
                int alpha = (rgb >> 24) & 0xff;
                if (alpha > 0) {
                    shadow.setRGB(x, y, (alpha << 24) | 0xffffff);
                } else {
                    shadow.setRGB(x, y, 0);
                }
            }
        }
        return shadow;
    }

    /** 剥离美术帧外圈的面板边框（黑色方框）：清掉最外圈 ring 像素。
     *  边框在切图后正好位于帧四周（裁剪贴边），角色与边框之间有空隙，故清一圈即可去框不伤角色。 */
    private static BufferedImage stripPanelBorder(BufferedImage src) {
        if (src == null) return null;
        int w = src.getWidth(), h = src.getHeight();
        int ring = Math.max(3, (int) Math.round(0.04 * Math.min(w, h)));
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                boolean edge = (x < ring || y < ring || x >= w - ring || y >= h - ring);
                if (!edge) out.setRGB(x, y, src.getRGB(x, y));
            }
        }
        return out;
    }

    private BufferedImage loadAndCropSingleFrame(String path) {
        BufferedImage sheet = ImageUtils.loadAndCleanImage(path);
        if (sheet == null) {
            System.err.println("Failed to load single frame: " + path);
            return null;
        }
        if (!path.contains("hero2")) {
            sheet = ImageUtils.unifyCharacterColors(sheet);
        }
        List<Rectangle> cells = new ArrayList<>();
        cells.add(new Rectangle(0, 0, sheet.getWidth(), sheet.getHeight()));
        BufferedImage[] frames = sliceAndCropFramesUnified(sheet, cells);
        if (frames != null && frames.length > 0) {
            return frames[0];
        }
        return null;
    }

    private BufferedImage[] loadAndSliceRunSheet(String path) {
        BufferedImage sheet = ImageUtils.loadAndCleanImage(path);
        if (sheet == null) {
            System.err.println("Failed to load run sheet: " + path);
            return null;
        }
        if (!path.contains("hero2")) {
            sheet = ImageUtils.unifyCharacterColors(sheet);
        }
        int w = sheet.getWidth();
        int h = sheet.getHeight();
        int cellW = w / 4;
        int cellH = h / 2;
        
        List<Rectangle> cells = new ArrayList<>();
        for (int row = 0; row < 2; row++) {
            for (int col = 0; col < 4; col++) {
                cells.add(new Rectangle(col * cellW, row * cellH, cellW, cellH));
            }
        }
        return sliceAndCropFramesUnified(sheet, cells);
    }

    // hero2 跑动图实际是「3 行 × 2 列」共 6 帧（不是 2×3）。按真实网格切分，
    // 否则 cellH=h/2 比真实帧高 h/3 大，一格会跨进相邻帧 → 跑动时出现两个人物叠影。
    private BufferedImage[] loadAndSliceRunSheet3X2(String path) {
        BufferedImage sheet = ImageUtils.loadAndCleanImage(path);
        if (sheet == null) {
            System.err.println("Failed to load run sheet 3x2: " + path);
            return null;
        }
        if (!path.contains("hero2")) {
            sheet = ImageUtils.unifyCharacterColors(sheet);
        }
        int w = sheet.getWidth();
        int h = sheet.getHeight();
        int cellW = w / 2; // 2 列
        int cellH = h / 3; // 3 行

        List<Rectangle> cells = new ArrayList<>();
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 2; col++) {
                cells.add(new Rectangle(col * cellW, row * cellH, cellW, cellH));
            }
        }
        return sliceAndCropFramesUnified(sheet, cells);
    }

    private BufferedImage[] loadAndSliceSkillSheet(String path, int layout) {
        BufferedImage sheet = ImageUtils.loadAndCleanImage(path);
        if (sheet == null) {
            System.err.println("Failed to load skill sheet: " + path);
            return null;
        }
        if (!path.contains("hero2")) {
            sheet = ImageUtils.unifyCharacterColors(sheet);
        }
        int sheetW = sheet.getWidth();
        int sheetH = sheet.getHeight();
        
        List<Rectangle> cells = new ArrayList<>();
        if (layout == 0) { // 1x3 水平排布
            int frameW = sheetW / 3;
            for (int i = 0; i < 3; i++) {
                cells.add(new Rectangle(i * frameW, 0, frameW, sheetH));
            }
        } else if (layout == 4) { // 1x3 水平排布 (仅切分 2x3 网格的上半部分)
            int frameW = sheetW / 3;
            int frameH = sheetH / 2;
            for (int i = 0; i < 3; i++) {
                cells.add(new Rectangle(i * frameW, 0, frameW, frameH));
            }
        } else if (layout == 3) { // 3x3 网格排布
            int cellW = sheetW / 3;
            int cellH = sheetH / 3;
            for (int r = 0; r < 3; r++) {
                for (int c = 0; c < 3; c++) {
                    cells.add(new Rectangle(c * cellW, r * cellH, cellW, cellH));
                }
            }
        } else if (layout == 5) { // 2x3 网格排布（2 行 × 3 列）
            int cellW = sheetW / 3;
            int cellH = sheetH / 2;
            for (int r = 0; r < 2; r++) {
                for (int c = 0; c < 3; c++) {
                    cells.add(new Rectangle(c * cellW, r * cellH, cellW, cellH));
                }
            }
        } else if (layout == 6) { // 3x2 网格排布（3 行 × 2 列；hero2 的 6 帧技能图为此布局）
            int cellW = sheetW / 2;
            int cellH = sheetH / 3;
            for (int r = 0; r < 3; r++) {
                for (int c = 0; c < 2; c++) {
                    cells.add(new Rectangle(c * cellW, r * cellH, cellW, cellH));
                }
            }
        } else { // 2x2 网格排布
            int cellW = sheetW / 2;
            int cellH = sheetH / 2;
            cells.add(new Rectangle(0, 0, cellW, cellH));
            cells.add(new Rectangle(cellW, 0, cellW, cellH));
            if (layout == 1) {
                cells.add(new Rectangle(0, cellH, cellW, cellH));
            } else {
                cells.add(new Rectangle(cellW, cellH, cellW, cellH));
            }
        }
        return sliceAndCropFramesUnified(sheet, cells);
    }

    private BufferedImage[] sliceAndCropFramesUnified(BufferedImage sheet, List<Rectangle> cells) {
        int num = cells.size();
        BufferedImage[] cleanedCells = new BufferedImage[num];
        
        int globalMinX = Integer.MAX_VALUE;
        int globalMaxX = Integer.MIN_VALUE;
        int globalMinY = Integer.MAX_VALUE;
        int globalMaxY = Integer.MIN_VALUE;
        java.util.List<Integer> bodyHeights = new java.util.ArrayList<>(); // 各帧角色包围盒高度（取中位数定标，剔除举刀等离群帧）

        int inset = 5;
        
        for (int i = 0; i < num; i++) {
            Rectangle rect = cells.get(i);
            if (rect == null) continue;
            
            int sx = rect.x + inset;
            int sy = rect.y + inset;
            int sw = rect.width - 2 * inset;
            int sh = rect.height - 2 * inset;
            
            BufferedImage sub = sheet.getSubimage(sx, sy, sw, sh);
            BufferedImage cleaned = ImageUtils.removeCheckerboardBackground(sub);
            cleanedCells[i] = cleaned;
            
            int minX = cleaned.getWidth();
            int maxX = -1;
            int minY = cleaned.getHeight();
            int maxY = -1;
            
            for (int y = 0; y < cleaned.getHeight(); y++) {
                for (int x = 0; x < cleaned.getWidth(); x++) {
                    int rgb = cleaned.getRGB(x, y);
                    int alpha = (rgb >> 24) & 0xFF;
                    if (alpha > 0) {
                        if (x < minX) minX = x;
                        if (x > maxX) maxX = x;
                        if (y < minY) minY = y;
                        if (y > maxY) maxY = y;
                    }
                }
            }
            
            if (maxX >= minX && maxY >= minY) {
                if (minX < globalMinX) globalMinX = minX;
                if (maxX > globalMaxX) globalMaxX = maxX;
                if (minY < globalMinY) globalMinY = minY;
                if (maxY > globalMaxY) globalMaxY = maxY;
                bodyHeights.add(maxY - minY + 1);
            }
        }
        
        BufferedImage[] cropped = new BufferedImage[num];
        if (globalMaxX >= globalMinX && globalMaxY >= globalMinY) {
            int cw = globalMaxX - globalMinX + 1;
            int ch = globalMaxY - globalMinY + 1;
            for (int i = 0; i < num; i++) {
                if (cleanedCells[i] != null) {
                    cropped[i] = cleanedCells[i].getSubimage(globalMinX, globalMinY, cw, ch);
                }
            }
        } else {
            for (int i = 0; i < num; i++) {
                cropped[i] = cleanedCells[i];
            }
        }

        // 以「角色身体中位高」定标缩放：用每帧包围盒高度的中位数（剔除举刀/劈砍等把刀刃伸出
        // 包围盒的离群帧）映射到绘制框高度。这样待机/跑动/技能的"身体"都是同一尺寸，而举刀等帧
        // 只是刀刃伸出画布上方（画布按帧自身尺寸可变，不裁切），不再把整个人物压小。
        double scale = 1.0;
        if (!bodyHeights.isEmpty()) {
            java.util.Collections.sort(bodyHeights);
            int medianH = bodyHeights.get(bodyHeights.size() / 2);
            if (medianH > 0) {
                scale = (double) this.height / medianH * 0.96;
            }
        }
        return ImageUtils.scaleFramesByFactor(cropped, scale);
    }

    public boolean isAwakened() {
        if (fighter != null && "saber".equals(fighter.id)) {
            return isBerserk;
        }
        return world.getComboCount() >= 15;
    }

    public void enterBerserk() {
        isBerserk = true;
        berserkTimer = 480; // 8秒 (8 * 60帧)
        
        SoundManager.playSound("parry_boom");
        world.triggerFlash(180);
        world.triggerScreenShake(12);
        
        double cx = x + width / 2;
        
        // 生成金红色火花气势
        for (int i = 0; i < 15; i++) {
            double ang = Math.PI * 2.0 * i / 15.0;
            world.spawnParticle(new Particle(Particle.Type.SPARK, cx, y + height / 2,
                    Math.cos(ang) * 7.0, Math.sin(ang) * 7.0, 30, new Color(230, 40, 40)));
        }
        world.spawnParticle(Particle.createSpecialText(cx - 30, y - 60, "狂战爆发!", new Color(230, 40, 40)));
    }

    public void onParrySuccess() {
        if ("swordsman".equals(fighter.id)) {
            qi = Math.min(MAX_QI, qi + 40);
            swordIntent = Math.min(MAX_SWORD_INTENT, swordIntent + 30);
        } else {
            rage = Math.min(MAX_RAGE, rage + 40);
            if (rage >= 100 && !isBerserk) {
                enterBerserk();
            }
        }
        recordHit("K_PARRY");
    }

    public void onHurt() {
        if ("saber".equals(fighter.id)) {
            rage = Math.min(MAX_RAGE, rage + 20); // 被击中回20怒气
            if (rage >= 100 && !isBerserk) {
                enterBerserk();
            }
        }
    }

    public void update(Dummy dummy) {
        // 应用重力
        vy += GRAVITY;
        y += vy;

        // 地面碰撞判定（2.5D：脚落在当前纵深地面线 depthY 上）
        int groundLimit = (int) depthY - height;
        if (y >= groundLimit) {
            y = groundLimit;
            vy = 0;
            onGround = true;
        } else {
            onGround = false;
        }

        // 冷却与就绪闪光递减（数据驱动：状态存于各 Skill，归零瞬间触发HUD闪光与提示音）
        for (Skill s : moveset.skills) {
            if (s.cd > 0) { s.cd--; if (s.cd == 0) onSkillReady(s); }
            if (s.readyFlash > 0) s.readyFlash--;
        }
        if (dodgeCD > 0) dodgeCD--;
        if (invincibleTimer > 0) invincibleTimer--;
        if (hintCooldown > 0) hintCooldown--;
        if (qiFlash > 0) qiFlash--;
        if (castLabelCooldown > 0) castLabelCooldown--;
        if (lastCastTimer > 0) lastCastTimer--;
        if (pendingSkill1ChainTimer > 0) {
            pendingSkill1ChainTimer--;
            if (pendingSkill1ChainTimer == 0) {
                pendingSkill1Chain = false;
            }
        }

        // 剑意/怒气衰减与狂战更新
        if ("swordsman".equals(fighter.id)) {
            if (world.getComboCount() == 0) {
                if (swordIntent > 0) {
                    swordIntent--;
                }
            }
        } else {
            if (isBerserk) {
                berserkTimer--;
                if (berserkTimer <= 0) {
                    isBerserk = false;
                    rage = 0;
                    world.spawnParticle(Particle.createSpecialText(x + width / 2 - 30, y - 60, "狂战结束", Color.LIGHT_GRAY));
                }
            }
        }

        // 连击接续时间递减
        if (chainWindowTimer > 0) {
            chainWindowTimer--;
        }

        // 御剑诀飞剑落地结算（独立于状态机，技能后摇结束后剑仍会继续落下）
        updateRainSwordStrikes(dummy);

        // 仅在 IDLE/RUN 时响应转向
        if (state == State.IDLE || state == State.RUN) {
            if (keyLeft) {
                facingRight = false;
            } else if (keyRight) {
                facingRight = true;
            }
        }

        // 输入缓冲：点按在硬直中不再丢失
        updateInputBuffer();

        boolean isAwakened = isAwakened();

        // 处理状态机与行为
        switch (state) {
            case IDLE:
                handleMovement();
                // 出招前转向木桩：确保技能朝向目标（dodge 的 Q/E 保留左右语义，不在此强制转向）。
                // 放在 trySkillN 之前，dash/突进类技能仍可在其后按需覆盖朝向。
                if (keySkill1 || keySkill2 || keySkill3 || keySkill4 || keySkill5 || keySkill6 || keySkill7 || keySkill8) {
                    facingRight = (x + width / 2.0) < dummy.getCenterX();
                }
                if (keyDodgeLeft || keyDodgeRight) {
                    tryDodge(dummy);
                } else if (keySkill1) {
                    trySkill1(dummy);
                } else if (keySkill2) {
                    trySkill2(dummy);
                } else if (keySkill3) {
                    trySkill3(dummy);
                } else if (keySkill4) {
                    trySkill4(dummy);
                } else if (keySkill5) {
                    trySkill5(dummy);
                } else if (keySkill6) {
                    trySkill6(dummy);
                } else if (keySkill7) {
                    trySkill7(dummy);
                } else if (keySkill8) {
                    trySkill8(dummy);
                } else if (onGround && keyJump) {
                    vy = JUMP_FORCE;
                }
                runTimer += 0.04; // 呼吸动画
                break;

            case RUN:
                handleMovement();
                // 出招前转向木桩：确保技能朝向目标（dodge 的 Q/E 保留左右语义，不在此强制转向）。
                // 放在 trySkillN 之前，dash/突进类技能仍可在其后按需覆盖朝向。
                if (keySkill1 || keySkill2 || keySkill3 || keySkill4 || keySkill5 || keySkill6 || keySkill7 || keySkill8) {
                    facingRight = (x + width / 2.0) < dummy.getCenterX();
                }
                if (keyDodgeLeft || keyDodgeRight) {
                    tryDodge(dummy);
                } else if (keySkill1) {
                    trySkill1(dummy);
                } else if (keySkill2) {
                    trySkill2(dummy);
                } else if (keySkill3) {
                    trySkill3(dummy);
                } else if (keySkill4) {
                    trySkill4(dummy);
                } else if (keySkill5) {
                    trySkill5(dummy);
                } else if (keySkill6) {
                    trySkill6(dummy);
                } else if (keySkill7) {
                    trySkill7(dummy);
                } else if (keySkill8) {
                    trySkill8(dummy);
                } else if (onGround && keyJump) {
                    vy = JUMP_FORCE;
                } else if (vx == 0) {
                    state = State.IDLE;
                }
                
                // 跑动动画与跑尘（步频与位移速度绑定）
                runTimer += Math.abs(vx) * 0.045;
                if (onGround) {
                    dustSpawnCooldown--;
                    if (dustSpawnCooldown <= 0) {
                        double dustX = x + width / 2 + (facingRight ? -15 : 15);
                        double dustY = y + height - 5;
                        world.spawnParticle(Particle.createDust(dustX, dustY, facingRight));
                        dustSpawnCooldown = 8;
                    }
                }

                // 觉醒状态下的跑动散落金色气流火花
                if (isAwakened && onGround && (int)(runTimer * 3) % 4 == 0) {
                    double sparkX = x + width / 2 + (facingRight ? -25 : 25);
                    double sparkY = y + height - 25;
                    double svx = facingRight ? -3.0 : 3.0;
                    Particle p = new Particle(Particle.Type.SPARK, sparkX, sparkY, svx, -1.0, 15, new Color(255, 200, 50));
                    world.spawnParticle(p);
                }
                break;

            case SKILL1: {
                if (keyDodgeLeft || keyDodgeRight) {
                    tryDodge(dummy);
                    if (state == State.DODGE) break;
                }
                
                // 检查取消转换
                if (checkComboCancel(dummy)) {
                    break;
                }
                if (consumePendingSkill1Chain(dummy)) {
                    break;
                }

                vx = 0;
                attackTimer++;
                
                if (attackTimer == 1) {
                    originalX = x;
                    originalY = y;
                }

                if (skill1Stage == 1) {
                    // 一叠：横扫
                    if (attackTimer >= 2 && attackTimer <= 6) {
                        double t = (double) (attackTimer - 1) / 5.0;
                        double curX = originalX + (dodgeTargetX - originalX) * t;
                        double curY = originalY + (dodgeTargetY - originalY) * t;
                        addSkillShadow(curX, curY, isAwakened, Math.toRadians(-60.0));
                    }
                    
                    if (attackTimer == 7) {
                        x = dodgeTargetX;
                        y = dodgeTargetY;
                        facingRight = dodgeTargetFacingRight;
                    }
                    
                    if (attackTimer == 8) {
                        Rectangle hitbox = new Rectangle(
                            facingRight ? (int)(x + width) : (int)(x - 90),
                            (int)(y + 10), 90, height - 20
                        );
                        if (dummy.getHurtbox().intersects(hitbox)) {
                            int dmg = isAwakened ? 15 : 10;
                            dummy.takeDamage(dmg);
                            if ("saber".equals(fighter.id)) {
                                registerSaberHit("J1", dmg);
                            } else {
                                world.addCombo();
                                recordHit("J1");
                                swordIntent = Math.min(MAX_SWORD_INTENT, swordIntent + 10);
                                qi = Math.min(MAX_QI, qi + 15);
                            }
                            chainWindowTimer = 16; // 续接窗口（放宽到16帧，容错更高、连段更顺）
                            
                            triggerHitEffects(dummy, dmg, isAwakened);
                        }
                        SoundManager.playSound("slash");
                        world.spawnParticle(Particle.createSlashArc(x + width/2, y + height/2, 1, facingRight));
                    }
                    
                    if (attackTimer >= 18) {
                        transitionToRecover(6, 3); // 6帧后摇，末尾3帧可取消
                    }
                } else if (skill1Stage == 2) {
                    // 二叠：上挑
                    if (attackTimer >= 2 && attackTimer <= 5) {
                        double step = (facingRight ? 7.5 : -7.5);
                        x += step;
                        addSkillShadow(x, y, isAwakened, Math.toRadians(-30.0));
                    }
                    
                    if (attackTimer == 6) {
                        Rectangle hitbox = new Rectangle(
                            facingRight ? (int)(x + width) : (int)(x - 100),
                            (int)(y - 20), 100, height + 10
                        );
                        if (dummy.getHurtbox().intersects(hitbox)) {
                            int dmg = isAwakened ? 18 : 12;
                            dummy.takeDamage(dmg);
                            if ("saber".equals(fighter.id)) {
                                registerSaberHit("J2", dmg);
                            } else {
                                world.addCombo();
                                recordHit("J2");
                                swordIntent = Math.min(MAX_SWORD_INTENT, swordIntent + 12);
                                qi = Math.min(MAX_QI, qi + 15);
                            }
                            chainWindowTimer = 16;

                            triggerHitEffects(dummy, dmg, isAwakened);
                        }
                        SoundManager.playSound("slash");
                        world.spawnParticle(Particle.createSlashArc(x + width/2, y + height/2, 2, facingRight));
                    }
                    
                    if (attackTimer >= 12) {
                        transitionToRecover(6, 3); // 6帧后摇，末尾3帧可取消
                    }
                } else {
                    // 三叠：突刺
                    if (attackTimer >= 2 && attackTimer <= 6) {
                        double step = (facingRight ? 18.0 : -18.0);
                        x += step;
                        addSkillShadow(x, y, isAwakened, Math.toRadians(0.0));
                    }
                    
                    if (attackTimer == 7) {
                        Rectangle hitbox = new Rectangle(
                            facingRight ? (int)(x + width) : (int)(x - 120),
                            (int)(y + 20), 120, height - 40
                        );
                        if (dummy.getHurtbox().intersects(hitbox)) {
                            int dmg = isAwakened ? 24 : 16;
                            dummy.takeDamage(dmg);
                            if ("saber".equals(fighter.id)) {
                                registerSaberHit("J3", dmg);
                            } else {
                                world.addCombo();
                                recordHit("J3");
                                swordIntent = Math.min(MAX_SWORD_INTENT, swordIntent + 18);
                                qi = Math.min(MAX_QI, qi + 15);
                            }
                            
                            triggerHitEffects(dummy, dmg, isAwakened);
                        }
                        SoundManager.playSound("slash");
                        world.spawnParticle(Particle.createSlashArc(x + width/2, y + height/2, 3, facingRight));
                    }
                    
                    if (attackTimer >= 14) {
                        // 14帧后摇。注意：收招期能否取消由 TIMELINES.get(SKILL1) 的窗口决定
                        // （当前可在前段取消进转/合），此处第二参数当前未被 RECOVER 读取。
                        transitionToRecover(14, 0);
                    }
                }
                break;
            }
            
            case SKILL2:
            case SKILL8: {
                // 通用时间线技能处理：打击帧/收招由 SkillTimeline 定义，命中经 activeSkill.effect
                // 数据驱动派发（③）。新增「时间线类」技能只需注册 timeline + 给 Skill 挂 effect，
                // 无需在此再加 case。
                if (keyDodgeLeft || keyDodgeRight) {
                    tryDodge(dummy);
                    if (state == State.DODGE) break;
                }
                vx = 0;
                attackTimer++;
                SkillTimeline tl = TIMELINES.get(state);
                if (tl != null && tl.hasEvent(attackTimer)) {
                    for (String ev : tl.getEvents(attackTimer)) {
                        if ("hit".equals(ev) && activeSkill != null && activeSkill.effect != null) {
                            activeSkill.effect.perform(this, dummy, world, isAwakened);
                        }
                    }
                }
                if (tl != null && attackTimer >= tl.endFrame) {
                    transitionToRecover(tl.recoveryFrames);
                }
                break;
            }

            case SKILL3: // 武功三：飞影多重瞬斩 (Omnislash 14连斩)
                if (keyDodgeLeft || keyDodgeRight) {
                    tryDodge(dummy);
                    if (state == State.DODGE) break;
                }
                vx = 0;
                attackTimer++;
                
                // 记录进入技能时的初始位置
                if (attackTimer == 1) {
                    originalX = x;
                    originalY = y;
                    originalFacingRight = facingRight;
                    skill3StrikeIndex = 0;
                    aggregatedDamage = 0;
                    comboDamageTextParticle = null;
                    
                    sancaiMatched = false;
                    checkComboRoutinesOnCast(State.SKILL3, dummy);
                    recordHit("L");
                    
                    if (swordIntent >= 50) {
                        swordIntent -= 30;
                        skill3MaxStrikes = 16;
                    } else {
                        skill3MaxStrikes = 14;
                    }
                }
                
                // 高频瞬斩：蓄势时提升为16击，但缩短每击间隔，避免大招拖沓。
                if (attackTimer >= SKILL3_STRIKE_INTERVAL
                        && attackTimer <= skill3MaxStrikes * SKILL3_STRIKE_INTERVAL
                        && attackTimer % SKILL3_STRIKE_INTERVAL == 0
                        && skill3StrikeIndex < skill3MaxStrikes) {
                    skill3StrikeIndex++;
                    performOmniStrike(dummy, skill3StrikeIndex, isAwakened);
                }
                
                int finishFrame = skill3MaxStrikes * SKILL3_STRIKE_INTERVAL + 8;
                if (attackTimer >= finishFrame) {
                    // 瞬斩结束后回到起手位置，避免大招把玩家强行留在木桩旁。
                    x = originalX;
                    y = originalY;
                    facingRight = originalFacingRight;
                    vx = 0;
                    vy = 0;
                    transitionToRecover(20);
                }
                break;

            case SKILL4:
                if (keyDodgeLeft || keyDodgeRight) {
                    tryDodge(dummy);
                    if (state == State.DODGE) break;
                }
                vx = 0;
                attackTimer++;
                
                if (attackTimer == 1) {
                    originalX = x;
                    originalY = y;
                    double playerCenterX = x + width / 2;
                    double dummyCenterX = dummy.x + dummy.width / 2;
                    boolean toRight = playerCenterX < dummyCenterX;
                    // Target position is behind the dummy
                    if (toRight) {
                        dodgeTargetX = dummy.x + dummy.width + 10;
                        dodgeTargetFacingRight = false;
                    } else {
                        dodgeTargetX = dummy.x - width - 10;
                        dodgeTargetFacingRight = true;
                    }
                    dodgeTargetX = Math.max(0, Math.min(GamePanel.WIDTH - width, dodgeTargetX));
                    dodgeTargetY = depthY - height;
                    SoundManager.playSound("omni");
                    
                    // 在起始位置生成轮廓白影视觉残留
                    if (whiteShadowFrame != null) {
                        double feetY = y + height;
                        boolean particleFacing = "saber".equals(fighter.id) ? !facingRight : facingRight;
                        world.spawnParticle(Particle.createWhiteShadow(x + width / 2, feetY, whiteShadowFrame, particleFacing, width));
                    }
                }
                
                // Spawn interpolated blurry afterimages during frames 2 to 12
                double dist = Math.abs(dodgeTargetX - originalX);
                int numShadows = 4 + (int) Math.round(3.0 * Math.min(dist, 300.0) / 300.0);
                numShadows = Math.max(4, Math.min(7, numShadows));
                
                for (int i = 0; i < numShadows; i++) {
                    int spawnFrame = 2 + (int) Math.round(10.0 * i / (numShadows - 1));
                    if (attackTimer == spawnFrame) {
                        double r = 0.65;
                        double t = (1.0 - Math.pow(r, i)) / (1.0 - Math.pow(r, numShadows - 1));
                        double curX = originalX + (dodgeTargetX - originalX) * t;
                        double curY = originalY + (dodgeTargetY - originalY) * t;
                        
                        // Spawn a special dark blurry shadow frame
                        ShadowFrame sf = new ShadowFrame();
                        sf.x = curX;
                        sf.y = curY;
                        sf.facingRight = facingRight;
                        sf.alpha = 0.5f - (float)t * 0.2f; // fade out along the path
                        sf.scaleX = 1.3;
                        sf.scaleY = 0.8;
                        sf.bobY = 0;
                        sf.tiltAngle = (facingRight ? 1 : -1) * Math.toRadians(25.0);
                        sf.swordAngle = Math.toRadians(-45.0);
                        sf.isAwakened = isAwakened;
                        sf.isOnBack = false; // 墨影瞬杀为拔剑状态
                        sf.runTimerVal = runTimer;
                        sf.state = state;
                        sf.attackTimerVal = attackTimer;
                        sf.decayRate = sf.alpha / 15.0f; // 0.25秒生存周期（15帧）
                        synchronized (shadowHistory) {
                            shadowHistory.add(sf);
                        }
                        break;
                    }
                }
                
                if (attackTimer == 13) {
                    // Perform the teleport, strike, and spawn ink brush slash particle
                    x = dodgeTargetX;
                    y = dodgeTargetY;
                    facingRight = dodgeTargetFacingRight;
                    
                    // 在到达的终点位置生成轮廓白影视觉残留
                    if (whiteShadowFrame != null) {
                        double feetY = y + height;
                        boolean particleFacing = "saber".equals(fighter.id) ? !facingRight : facingRight;
                        world.spawnParticle(Particle.createWhiteShadow(x + width / 2, feetY, whiteShadowFrame, particleFacing, width));
                    }
                    
                    // Deal damage
                    int baseDmg = 25;
                    int dmg = isAwakened ? (int)(baseDmg * 1.5) : baseDmg;
                    dummy.takeDamage(dmg);
                    world.addCombo();
                    recordHit("I");
                    
                    // Spawn custom ink brush slash particle
                    double startX = originalX + width / 2;
                    double startY = originalY + height / 2;
                    double endX = x + width / 2;
                    double endY = y + height / 2;
                    world.spawnParticle(Particle.createInkBrushSlash(startX, startY, endX, endY));
                    
                    // Audio and visual feedback
                    SoundManager.playSound("parry_boom");
                    world.spawnParticle(Particle.createSpecialText(dummy.x + dummy.width / 2 - 40, dummy.y - 15, "墨影瞬杀!", new Color(40, 40, 45)));
                    world.triggerScreenShake(12);
                    world.triggerHitStop(isAwakened ? 5 : 4);
                    boolean hitFromLeft = x + width / 2 < dummy.x + dummy.width / 2;
                    dummy.applyKnockback(12.0, hitFromLeft);
                    // 墨影瞬杀在木桩脚下生成墨汁溅射
                    world.spawnParticle(Particle.createInkSplash(dummy.x + dummy.width / 2, GamePanel.GROUND_Y));
                    
                    // Spawn dark ink splatters
                    double hitX = dummy.x + dummy.width / 2;
                    double hitY = dummy.y + dummy.height / 2;
                    for (int i = 0; i < 8; i++) {
                        world.spawnParticle(Particle.createDust(hitX, hitY, ThreadLocalRandom.current().nextBoolean()));
                    }
                }
                
                if (attackTimer >= 31) {
                    transitionToRecover(20);
                }
                break;

            case SKILL5: // 武功五：御剑诀 / 拔刀·一闪
                if (keyDodgeLeft || keyDodgeRight) {
                    tryDodge(dummy);
                    if (state == State.DODGE) break;
                }
                if ("saber".equals(fighter.id)) {
                    updateDaokeBattou(dummy);
                } else {
                    vx = 0;
                    attackTimer++;

                    if (attackTimer == 1) {
                        // 蓄力气场：落叶受真气外推上浮
                        world.pushLeavesRadial(x + width / 2.0, y + height / 2.0, 10, 180);
                        SoundManager.playSound("slash");
                    }

                    // 蓄力后每隔数帧降下一柄飞剑 (使用动态的最大飞剑数)
                    if (attackTimer >= SKILL5_FIRST_SWORD_FRAME
                            && attackTimer < SKILL5_FIRST_SWORD_FRAME + skill5MaxSwords * SKILL5_SWORD_INTERVAL
                            && (attackTimer - SKILL5_FIRST_SWORD_FRAME) % SKILL5_SWORD_INTERVAL == 0) {
                        int dmg = isAwakened ? 12 : 8;
                        spawnRainSword(dummy, isAwakened, dmg);
                    }

                    if (attackTimer >= SKILL5_FIRST_SWORD_FRAME + skill5MaxSwords * SKILL5_SWORD_INTERVAL) {
                        transitionToRecover(20);
                    }
                }
                break;

            case SKILL6: {
                // 踏雪穿花步 / 碾步
                if (keyDodgeLeft || keyDodgeRight) {
                    tryDodge(dummy);
                    if (state == State.DODGE) break;
                }
                
                // 检查取消转换
                if (checkComboCancel(dummy)) {
                    break;
                }
                
                vx = 0;
                attackTimer++;
                
                if (attackTimer == 1) {
                    originalX = x;
                    originalY = y;
                }
                
                // 帧 2-4：快速滑步
                if (attackTimer >= 2 && attackTimer <= 4) {
                    double t = (double) (attackTimer - 1) / 3.0;
                    x = originalX + (dodgeTargetX - originalX) * t;
                    y = originalY + (dodgeTargetY - originalY) * t;
                    if ("saber".equals(fighter.id)) {
                        // 刀客拖刀尘埃粒子
                        world.spawnParticle(Particle.createDust(x + width/2, y + height - 10, facingRight));
                    } else {
                        world.spawnParticle(Particle.createLeaf(x + width/2, y + height - 10));
                    }
                }
                
                if (attackTimer == 5) {
                    x = dodgeTargetX;
                    y = dodgeTargetY;
                    
                    // 命中判定
                    Rectangle hitbox = new Rectangle(
                        facingRight ? (int)(x + width) : (int)(x - 70),
                        (int)(y + 10), 70, height - 20
                    );
                    if (dummy.getHurtbox().intersects(hitbox)) {
                        int dmg = isAwakened ? 12 : 8;
                        dummy.takeDamage(dmg);
                        if ("saber".equals(fighter.id)) {
                            registerSaberHit("H", dmg);
                        } else {
                            world.addCombo();
                            recordHit("H");
                            swordIntent = Math.min(MAX_SWORD_INTENT, swordIntent + 10);
                        }
                        
                        triggerHitEffects(dummy, dmg, isAwakened);
                        
                        // 产生大量花瓣/落叶 / 火花
                        for (int i = 0; i < 6; i++) {
                            if ("saber".equals(fighter.id)) {
                                world.spawnParticle(new Particle(Particle.Type.SPARK, dummy.getCenterX(), dummy.y + dummy.height/2,
                                        java.util.concurrent.ThreadLocalRandom.current().nextDouble(-3, 3), java.util.concurrent.ThreadLocalRandom.current().nextDouble(-4, -1),
                                        15, new Color(230, 80, 40)));
                            } else {
                                world.spawnParticle(Particle.createLeaf(dummy.getCenterX(), dummy.y + dummy.height/2));
                            }
                        }
                    }
                    SoundManager.playSound("slash");
                    world.spawnParticle(Particle.createSlashArc(x + width/2, y + height/2, 1, facingRight));
                }
                
                if (attackTimer >= 15) {
                    transitionToRecover(8); // 8帧收招硬直
                }
                break;
            }

            case SKILL7: {
                // 万剑归宗 / 裂地斩
                if ("saber".equals(fighter.id)) {
                    updateDaokeLiedi(dummy);
                } else {
                    vx = 0;
                    attackTimer++;

                    if (attackTimer == 1) {
                        originalX = x;
                        originalY = y;
                        aggregatedDamage = 0;
                        comboDamageTextParticle = null;
                    }

                    // 帧 1-18：缓慢上升悬浮与屏幕闪烁
                    if (attackTimer <= 18) {
                        y -= 1.5; // 缓慢上升漂移
                        world.triggerFlash((int)(180.0 * (attackTimer / 18.0)));
                        world.pushLeavesRadial(x + width/2, y + height, 8, 200);
                    }

                    // 帧 19：召出环绕剑阵粒子，触发特大白闪
                    if (attackTimer == 19) {
                        world.triggerFlash(200);
                        SoundManager.playSound("parry_boom");
                        
                        double cx = x + width / 2;
                        double cy = y + height / 2;
                        for (int i = 0; i < 18; i++) {
                            double ang = Math.PI * 2.0 * i / 18.0;
                            world.spawnParticle(new Particle(Particle.Type.SPARK, cx, cy,
                                    Math.cos(ang) * 9.0, Math.sin(ang) * 9.0 - 2.0, 35, new Color(220, 240, 255)));
                        }
                        world.spawnParticle(Particle.createTaijiSymbol(cx, cy));
                    }

                    // 帧 20-56：每 3 帧降下一柄飞剑
                    int swordCount = guizongMatched ? 16 : 12;
                    int spawnInterval = 3;
                    int startSpawnFrame = 20;
                    if (attackTimer >= startSpawnFrame && attackTimer < startSpawnFrame + swordCount * spawnInterval) {
                        int offset = attackTimer - startSpawnFrame;
                        if (offset % spawnInterval == 0) {
                            int dmg = isAwakened ? 18 : 12;
                            if (guizongMatched) {
                                dmg = (int)(dmg * 1.2);
                            }
                            spawnRainSword(dummy, isAwakened, dmg);
                        }
                    }

                    int sheatheFrame = guizongMatched ? 85 : 75;
                    int endFrame = sheatheFrame + 20;

                    // 期间玩家保持在空中，做悬浮微颤动
                    if (attackTimer > 18 && attackTimer < sheatheFrame) {
                        y = originalY - 27.0 + Math.sin(attackTimer * 0.2) * 2.0;
                    }

                    // 帧 sheatheFrame：开始收势归鞘
                    if (attackTimer == sheatheFrame) {
                        SoundManager.playSound("hit"); // 归鞘清音
                        String calligraphy = guizongMatched ? "萬劍歸宗" : "万剑归宗";
                        Color fontColor = guizongMatched ? new Color(255, 215, 0) : new Color(220, 240, 255);
                        world.spawnParticle(Particle.createSpecialText(x + width/2 - 40, y - 60, calligraphy, fontColor));
                        
                        if (guizongMatched) {
                            world.triggerTranscendBurst();
                        }
                    }

                    // 帧 endFrame：收势完毕，回到地面，进入 RECOVER
                    if (attackTimer >= endFrame) {
                        y = depthY - height; // 确保稳稳落回地面
                        transitionToRecover(20); // 20帧硬直
                    }
                }
                break;
            }

            case DODGE:
                updateDodge();
                break;

            case RECOVER:
                if (consumePendingSkill1Chain(dummy)) {
                    break;
                }
                // 仅在非受击硬直（lastSkillState != IDLE）时允许闪避打断收招硬直
                if (lastSkillState != State.IDLE && (keyDodgeLeft || keyDodgeRight)) {
                    tryDodge(dummy);
                    if (state == State.DODGE) break;
                }
                // 后摇后段（约过 40% 后）允许用移动键提前脱离，避免被钉在原地看完收招；
                // 仅限技能后摇，受击硬直（lastSkillState==IDLE）不可位移取消，保证木桩反击有效。
                if (lastSkillState != State.IDLE && (keyLeft || keyRight)
                        && currentRecoveryFrames > 0 && attackTimer <= currentRecoveryFrames * 0.6) {
                    state = State.IDLE;
                    handleMovement(); // 立即转向/起步，无 1 帧延迟
                    break;
                }
                // 击退后在 RECOVER 状态下进行减速
                vx *= 0.85;
                x += vx;

                // 技能取消窗口：收招硬直的最后 N 帧内可直接转入新技能（大招不可取消）
                SkillTimeline cancelTl = TIMELINES.get(lastSkillState);
                if (cancelTl != null && cancelTl.cancelWindowFrames > 0) {
                    int windowStart = cancelTl.recoveryFrames - cancelTl.cancelWindowFrames;
                    if (attackTimer > windowStart) {
                        boolean cancelled = tryCancelIntoSkill(dummy);
                        if (cancelled) break; // 取消成功，状态已切换，跳出 RECOVER 处理
                    }
                }

                attackTimer--;
                if (attackTimer <= 0) {
                    state = State.IDLE;
                    // 自然收刀完毕：播放收刀音效与粒子
                    SoundManager.playSound("hit");
                    spawnCastLabel(20, 45, "收刀", Color.LIGHT_GRAY);
                    double sx = x + width / 2 + (facingRight ? 15 : -15);
                    double sy = y + height - height * 0.45;
                    for (int i = 0; i < 4; i++) {
                        ThreadLocalRandom r2 = ThreadLocalRandom.current();
                        world.spawnParticle(new Particle(Particle.Type.SPARK, sx, sy, (r2.nextDouble() - 0.5) * 2, (r2.nextDouble() - 0.5) * 2, 10, Color.WHITE));
                    }
                }
                break;
        }

        // 更新残影历史
        updateShadows(isAwakened);

        // 剑尖拖尾生成：挥剑阶段连接相邻帧剑尖坐标
        updateSwordTip(isAwakened);

        // 觉醒状态持续气焰：每5帧在脚底生成上升墨色气流
        frameCounter++;
        if (isAwakened && frameCounter % 5 == 0) {
            ThreadLocalRandom r = ThreadLocalRandom.current();
            double ax = x + width / 2 + (r.nextDouble() - 0.5) * 20;
            double ay = y + height;
            world.spawnParticle(Particle.createDarkAura(ax, ay));
        }

        // 边界控制 (只在非瞬移状态SKILL3限制边界)
        if (state != State.SKILL3) {
            if (x < 0) x = 0;
            if (x > 800 - width) x = 800 - width;
        }
    }

    private void handleMovement() {
        vx = 0;
        if (keyLeft) {
            vx = -WALK_SPEED;
            if (onGround) state = State.RUN;
        }
        if (keyRight) {
            vx = WALK_SPEED;
            if (onGround) state = State.RUN;
        }
        x += vx;

        // 2.5D 纵深移动：仅在地面上可上下走，移动地面线 depthY 并让脚跟随
        if (onGround) {
            double dz = 0;
            if (keyUp) dz -= DEPTH_SPEED;   // 上=向远处
            if (keyDown) dz += DEPTH_SPEED; // 下=向近处
            if (dz != 0) {
                depthY = Math.max(DEPTH_TOP, Math.min(DEPTH_BOTTOM, depthY + dz));
                y = depthY - height; // 脚贴住新地面线
                state = State.RUN;
            }
        }
    }

    private void startSkill(State skillState) {
        startSkill(skillState, skillState.name());
    }

    private void startSkill(State skillState, String skillId) {
        state = skillState;
        attackTimer = 0;
        markSkillCast(skillId);
        if (skillState == State.SKILL3) {
            skill3StrikeIndex = 0;
        }
        vx = 0; // 施展武功时人物不要往前移动，清除速度
        keySkill1 = false;
        keySkill2 = false;
        keySkill3 = false;
        keySkill4 = false;
        keySkill5 = false;
        keySkill6 = false;
        keySkill7 = false;
        keySkill8 = false;
        keyDodgeLeft = false;
        keyDodgeRight = false;
    }

    private void markSkillCast(String skillId) {
        if (skillId == null) return;
        lastCastSkillId = skillId;
        lastCastTimer = CAST_HUD_FLASH_FRAMES;
    }

    private void transitionToRecover(int recoveryFrames) {
        SkillTimeline tl = TIMELINES.get(state);
        int cancelFrames = (tl != null) ? tl.cancelWindowFrames : 0;
        transitionToRecover(recoveryFrames, cancelFrames);
    }

    private void transitionToRecover(int recoveryFrames, int cancelWindowFrames) {
        lastSkillState = state;
        state = State.RECOVER;
        attackTimer = recoveryFrames;
        currentRecoveryFrames = recoveryFrames;
        currentCancelWindowFrames = cancelWindowFrames;
    }

    // 被击中进入硬直：必须清空取消上下文（lastSkillState 置 IDLE 无时间线），
    // 否则残留的技能取消窗口会让受击硬直几乎全程可取消，木桩反击形同虚设
    public void enterHitstun(int frames) {
        lastSkillState = State.IDLE;
        state = State.RECOVER;
        attackTimer = frames;
    }

    /** 玩家受到 BOSS 伤害（v5）。低难度第一版：力竭即原地满血重整，不做 game over。 */
    public void takePlayerDamage(int amount) {
        hp -= amount;
        if (hp <= 0) {
            hp = maxHp;
            world.spawnParticle(Particle.createSpecialText(x + width / 2 - 30, y - 70, "力竭·重整", new Color(255, 90, 90)));
        }
    }

    /**
     * 技能取消窗口尝试：在 RECOVER 硬直期内检查是否有预输入的新技能/闪避，
     * 若有则直接调用对应 try 方法。成功时状态会从 RECOVER 切走，并清空输入缓冲。
     */
    private boolean tryCancelIntoSkill(Dummy dummy) {
        // Enforce cancel routes based on lastSkillState (which is the skill we are recovering from)
        if (lastSkillState == State.SKILL1) {
            // Can cancel into H (8), K (2), I (4), U (5), L (3), O (9)
            if (keySkill6 || bufferedAction == 8) {
                bufferedAction = 0; bufferTimer = 0;
                trySkill6(dummy);
            } else if (keySkill2 || bufferedAction == 2) {
                bufferedAction = 0; bufferTimer = 0;
                trySkill2(dummy);
            } else if (keySkill4 || bufferedAction == 4) {
                bufferedAction = 0; bufferTimer = 0;
                trySkill4(dummy);
            } else if (keySkill5 || bufferedAction == 5) {
                bufferedAction = 0; bufferTimer = 0;
                trySkill5(dummy);
            } else if (keySkill3 || bufferedAction == 3) {
                bufferedAction = 0; bufferTimer = 0;
                trySkill3(dummy);
            } else if (keySkill7 || bufferedAction == 9) {
                bufferedAction = 0; bufferTimer = 0;
                trySkill7(dummy);
            } else if (keyDodgeLeft || keyDodgeRight || bufferedAction == 6 || bufferedAction == 7) {
                if (bufferedAction == 6) keyDodgeLeft = true;
                else if (bufferedAction == 7) keyDodgeRight = true;
                bufferedAction = 0; bufferTimer = 0;
                tryDodge(dummy);
            }
        } else if (lastSkillState == State.SKILL6) {
            // Can cancel into K (2), I (4), U (5), L (3), O (9)
            if (keySkill2 || bufferedAction == 2) {
                bufferedAction = 0; bufferTimer = 0;
                trySkill2(dummy);
            } else if (keySkill4 || bufferedAction == 4) {
                bufferedAction = 0; bufferTimer = 0;
                trySkill4(dummy);
            } else if (keySkill5 || bufferedAction == 5) {
                bufferedAction = 0; bufferTimer = 0;
                trySkill5(dummy);
            } else if (keySkill3 || bufferedAction == 3) {
                bufferedAction = 0; bufferTimer = 0;
                trySkill3(dummy);
            } else if (keySkill7 || bufferedAction == 9) {
                bufferedAction = 0; bufferTimer = 0;
                trySkill7(dummy);
            } else if (keyDodgeLeft || keyDodgeRight || bufferedAction == 6 || bufferedAction == 7) {
                if (bufferedAction == 6) keyDodgeLeft = true;
                else if (bufferedAction == 7) keyDodgeRight = true;
                bufferedAction = 0; bufferTimer = 0;
                tryDodge(dummy);
            }
        } else if (lastSkillState == State.SKILL2) {
            // Can cancel into I (4), U (5), L (3), O (9)
            if (keySkill4 || bufferedAction == 4) {
                bufferedAction = 0; bufferTimer = 0;
                trySkill4(dummy);
            } else if (keySkill5 || bufferedAction == 5) {
                bufferedAction = 0; bufferTimer = 0;
                trySkill5(dummy);
            } else if (keySkill3 || bufferedAction == 3) {
                bufferedAction = 0; bufferTimer = 0;
                trySkill3(dummy);
            } else if (keySkill7 || bufferedAction == 9) {
                bufferedAction = 0; bufferTimer = 0;
                trySkill7(dummy);
            } else if (keyDodgeLeft || keyDodgeRight || bufferedAction == 6 || bufferedAction == 7) {
                if (bufferedAction == 6) keyDodgeLeft = true;
                else if (bufferedAction == 7) keyDodgeRight = true;
                bufferedAction = 0; bufferTimer = 0;
                tryDodge(dummy);
            }
        } else if (lastSkillState == State.SKILL4) {
            // Can cancel into U (5), L (3), O (9)
            if (keySkill5 || bufferedAction == 5) {
                bufferedAction = 0; bufferTimer = 0;
                trySkill5(dummy);
            } else if (keySkill3 || bufferedAction == 3) {
                bufferedAction = 0; bufferTimer = 0;
                trySkill3(dummy);
            } else if (keySkill7 || bufferedAction == 9) {
                bufferedAction = 0; bufferTimer = 0;
                trySkill7(dummy);
            } else if (keyDodgeLeft || keyDodgeRight || bufferedAction == 6 || bufferedAction == 7) {
                if (bufferedAction == 6) keyDodgeLeft = true;
                else if (bufferedAction == 7) keyDodgeRight = true;
                bufferedAction = 0; bufferTimer = 0;
                tryDodge(dummy);
            }
        } else if (lastSkillState == State.SKILL5) {
            // Can cancel into L (3), O (9)
            if (keySkill3 || bufferedAction == 3) {
                bufferedAction = 0; bufferTimer = 0;
                trySkill3(dummy);
            } else if (keySkill7 || bufferedAction == 9) {
                bufferedAction = 0; bufferTimer = 0;
                trySkill7(dummy);
            } else if (keyDodgeLeft || keyDodgeRight || bufferedAction == 6 || bufferedAction == 7) {
                if (bufferedAction == 6) keyDodgeLeft = true;
                else if (bufferedAction == 7) keyDodgeRight = true;
                bufferedAction = 0; bufferTimer = 0;
                tryDodge(dummy);
            }
        } else {
            if (keyDodgeLeft || keyDodgeRight || bufferedAction == 6 || bufferedAction == 7) {
                if (bufferedAction == 6) keyDodgeLeft = true;
                else if (bufferedAction == 7) keyDodgeRight = true;
                bufferedAction = 0; bufferTimer = 0;
                tryDodge(dummy);
            }
        }
        return state != State.RECOVER;
    }

    private boolean consumePendingSkill1Chain(Dummy dummy) {
        boolean wantsChain = pendingSkill1Chain || keySkill1 || bufferedAction == 1;
        if (!wantsChain || chainWindowTimer <= 0) {
            return false;
        }
        pendingSkill1Chain = false;
        pendingSkill1ChainTimer = 0;
        bufferedAction = 0;
        bufferTimer = 0;
        keySkill1 = false;
        trySkill1(dummy);
        return state == State.SKILL1;
    }

    private boolean checkComboCancel(Dummy dummy) {
        if (state == State.SKILL1) {
            boolean afterHit = false;
            if (skill1Stage == 1 && attackTimer >= 8) afterHit = true;
            else if (skill1Stage == 2 && attackTimer >= 6) afterHit = true;
            else if (skill1Stage == 3 && attackTimer >= 7) afterHit = true;
            
            if (afterHit) {
                if (keySkill6 || bufferedAction == 8) { // H
                    bufferedAction = 0; bufferTimer = 0;
                    trySkill6(dummy);
                    return state == State.SKILL6;
                } else if (keySkill2 || bufferedAction == 2) { // K
                    bufferedAction = 0; bufferTimer = 0;
                    trySkill2(dummy);
                    return state == State.SKILL2;
                } else if (keySkill4 || bufferedAction == 4) { // I
                    bufferedAction = 0; bufferTimer = 0;
                    trySkill4(dummy);
                    return state == State.SKILL4;
                } else if (keySkill5 || bufferedAction == 5) { // U
                    bufferedAction = 0; bufferTimer = 0;
                    trySkill5(dummy);
                    return state == State.SKILL5;
                } else if (keySkill3 || bufferedAction == 3) { // L
                    bufferedAction = 0; bufferTimer = 0;
                    trySkill3(dummy);
                    return state == State.SKILL3;
                } else if (keySkill7 || bufferedAction == 9) { // O
                    bufferedAction = 0; bufferTimer = 0;
                    trySkill7(dummy);
                    return state == State.SKILL7;
                }
            }
        } else if (state == State.SKILL6) {
            if (attackTimer >= 5 && attackTimer <= 15) {
                if (keySkill2 || bufferedAction == 2) {
                    bufferedAction = 0; bufferTimer = 0;
                    trySkill2(dummy);
                    return state == State.SKILL2;
                } else if (keySkill4 || bufferedAction == 4) {
                    bufferedAction = 0; bufferTimer = 0;
                    trySkill4(dummy);
                    return state == State.SKILL4;
                } else if (keySkill5 || bufferedAction == 5) {
                    bufferedAction = 0; bufferTimer = 0;
                    trySkill5(dummy);
                    return state == State.SKILL5;
                } else if (keySkill3 || bufferedAction == 3) {
                    bufferedAction = 0; bufferTimer = 0;
                    trySkill3(dummy);
                    return state == State.SKILL3;
                } else if (keySkill7 || bufferedAction == 9) {
                    bufferedAction = 0; bufferTimer = 0;
                    trySkill7(dummy);
                    return state == State.SKILL7;
                }
            }
        } else if (state == State.SKILL4) {
            if (attackTimer >= 10 && attackTimer <= 21) {
                if (keySkill5 || bufferedAction == 5) {
                    bufferedAction = 0; bufferTimer = 0;
                    trySkill5(dummy);
                    return state == State.SKILL5;
                } else if (keySkill3 || bufferedAction == 3) {
                    bufferedAction = 0; bufferTimer = 0;
                    trySkill3(dummy);
                    return state == State.SKILL3;
                } else if (keySkill7 || bufferedAction == 9) {
                    bufferedAction = 0; bufferTimer = 0;
                    trySkill7(dummy);
                    return state == State.SKILL7;
                }
            }
        }
        return false;
    }

    // 技能冷却就绪：置HUD闪白帧并播放提示音
    private void onSkillReady(Skill s) {
        if (s != null) s.readyFlash = 6;
        SoundManager.playSound("ready");
    }

    // 输入缓冲：不可施放状态下记录最后一次按键意图，回到IDLE/RUN时转写回按键标志，
    // 由本帧状态机正常消费（仍走距离/内力/CD校验）
    private void updateInputBuffer() {
        if ((state == State.SKILL1 || (state == State.RECOVER && lastSkillState == State.SKILL1)) && keySkill1) {
            pendingSkill1Chain = true;
            pendingSkill1ChainTimer = SKILL1_CHAIN_BUFFER_FRAMES;
            keySkill1 = false;
            if (bufferedAction == 1) {
                bufferedAction = 0;
                bufferTimer = 0;
            }
        }
        if (state != State.IDLE && state != State.RUN) {
            if (keySkill1) { bufferedAction = 1; bufferTimer = INPUT_BUFFER_FRAMES; }
            else if (keySkill2) { bufferedAction = 2; bufferTimer = INPUT_BUFFER_FRAMES; }
            else if (keySkill3) { bufferedAction = 3; bufferTimer = INPUT_BUFFER_FRAMES; }
            else if (keySkill4) { bufferedAction = 4; bufferTimer = INPUT_BUFFER_FRAMES; }
            else if (keySkill5) { bufferedAction = 5; bufferTimer = INPUT_BUFFER_FRAMES; }
            else if (keySkill6) { bufferedAction = 8; bufferTimer = INPUT_BUFFER_FRAMES; }
            else if (keySkill7) { bufferedAction = 9; bufferTimer = INPUT_BUFFER_FRAMES; }
            else if (keyDodgeLeft) { bufferedAction = 6; bufferTimer = INPUT_BUFFER_FRAMES; }
            else if (keyDodgeRight) { bufferedAction = 7; bufferTimer = INPUT_BUFFER_FRAMES; }
        } else if (bufferedAction != 0) {
            switch (bufferedAction) {
                case 1: keySkill1 = true; break;
                case 2: keySkill2 = true; break;
                case 3: keySkill3 = true; break;
                case 4: keySkill4 = true; break;
                case 5: keySkill5 = true; break;
                case 6: keyDodgeLeft = true; break;
                case 7: keyDodgeRight = true; break;
                case 8: keySkill6 = true; break;
                case 9: keySkill7 = true; break;
            }
            bufferedAction = 0;
            bufferTimer = 0;
        }
        if (bufferTimer > 0) {
            bufferTimer--;
            if (bufferTimer == 0) {
                bufferedAction = 0;
            }
        }
    }

    // 御剑诀：生成一柄从天而降的飞剑（视觉粒子），并登记落点结算
    private void spawnRainSword(Dummy dummy, boolean isAwakened, int dmg) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double targetX = dummy.getCenterX() + (r.nextDouble() - 0.5) * 90; // ±45散布（含击退位移）
        double targetY = dummy.y + dummy.height - 40 + (r.nextDouble() - 0.5) * 30;
        double startX = targetX + (r.nextDouble() - 0.5) * 150; // 入射倾角加大，飞剑成扇形斜插而下而非清一色竖直
        world.spawnParticle(Particle.createRainSword(startX, -20, targetX, targetY, dmg));
        SoundManager.playSound("omni");

        // 登记到空闲结算槽位
        for (int i = 0; i < rainSwordLandTimer.length; i++) {
            if (rainSwordLandTimer[i] <= 0) {
                rainSwordLandTimer[i] = SKILL5_FLIGHT_FRAMES;
                rainSwordLandX[i] = targetX;
                rainSwordLandY[i] = targetY;
                rainSwordDamage[i] = dmg;
                break;
            }
        }
    }

    // 御剑诀飞剑落地：在玩家时间线（安全的update阶段）结算命中，粒子不参与判定
    private void updateRainSwordStrikes(Dummy dummy) {
        for (int i = 0; i < rainSwordLandTimer.length; i++) {
            if (rainSwordLandTimer[i] > 0) {
                rainSwordLandTimer[i]--;
                if (rainSwordLandTimer[i] == 0) {
                    resolveRainSwordHit(dummy, rainSwordLandX[i], rainSwordLandY[i], rainSwordDamage[i]);
                }
            }
        }
    }

    private void addAggregatedDamage(double dx, double dy, int dmg, boolean isCrit) {
        aggregatedDamage += dmg;
        if (comboDamageTextParticle == null || comboDamageTextParticle.life <= 0) {
            comboDamageTextParticle = Particle.createDamageText(dx, dy, aggregatedDamage, isCrit);
            world.spawnParticle(comboDamageTextParticle);
        } else {
            comboDamageTextParticle.text = String.valueOf(aggregatedDamage) + (isCrit ? "!" : "");
            comboDamageTextParticle.isCrit = isCrit;
            comboDamageTextParticle.color = isCrit ? Color.YELLOW : Color.RED;
            comboDamageTextParticle.life = 45;
            comboDamageTextParticle.x = dx;
            comboDamageTextParticle.y = dy;
        }
    }

    public void recordHit(String skillName) {
        hitHistory.add(new HitRecord(skillName, frameCounter));
    }

    public void resetComboStates() {
        hitHistory.clear();
        sancaiMatched = false;
        yingshaMatched = false;
        guizongMatched = false;
    }

    public boolean isComboChapterActive(String chapter) {
        if (world.getComboCount() == 0) return false;
        // 数据驱动：章法映射来自 moveset（每招声明自己的 hitTags 与 chapter），
        // 取代原先硬编码的 tag→章法 链。行为与旧实现等价。
        for (HitRecord hr : hitHistory) {
            if (chapter.equals(moveset.chapterForTag(hr.skillName))) {
                return true;
            }
        }
        return false;
    }

    public void checkComboRoutinesOnCast(State skillState, Dummy dummy) {
        long now = frameCounter;
        int size = hitHistory.size();
        double dummyCx = dummy != null ? dummy.getCenterX() : x;
        double dummyY = dummy != null ? dummy.y : y;
        
        if (skillState == State.SKILL3) { // L (飞影多重瞬斩) - 三才剑诀
            // J1 -> J2 -> J3 -> K -> L
            if (size >= 4) {
                HitRecord hK = hitHistory.get(size - 1);
                HitRecord hJ3 = hitHistory.get(size - 2);
                HitRecord hJ2 = hitHistory.get(size - 3);
                HitRecord hJ1 = hitHistory.get(size - 4);
                
                if (hK.skillName.equals("K") && 
                    hJ3.skillName.equals("J3") && 
                    hJ2.skillName.equals("J2") && 
                    hJ1.skillName.equals("J1")) {
                    
                    long diffKL = now - hK.frameTime;
                    long diffJ3K = hK.frameTime - hJ3.frameTime;
                    long diffJ2J3 = hJ3.frameTime - hJ2.frameTime;
                    long diffJ1J2 = hJ2.frameTime - hJ1.frameTime;
                    
                    if (diffKL <= 40 && diffJ3K <= 28 && diffJ2J3 <= 12 && diffJ1J2 <= 12) {
                        sancaiMatched = true;
                        world.spawnParticle(Particle.createSpecialText(x + width/2 - 40, y - 75, "三才剑诀!", Color.YELLOW));
                        world.spawnParticle(Particle.createSpecialText(dummyCx - 30, dummyY - 45, "「三才剑诀」", new Color(255, 215, 0)));
                    }
                }
            }
        } else if (skillState == State.SKILL5) { // U (御剑诀) - 影杀剑诀
            // J1 -> I -> U
            if (size >= 2) {
                HitRecord hI = hitHistory.get(size - 1);
                HitRecord hJ1 = hitHistory.get(size - 2);
                
                if (hI.skillName.equals("I") && hJ1.skillName.equals("J1")) {
                    long diffIU = now - hI.frameTime;
                    long diffJ1I = hI.frameTime - hJ1.frameTime;
                    
                    if (diffIU <= 8 && diffJ1I <= 22) {
                        yingshaMatched = true;
                        world.spawnParticle(Particle.createSpecialText(x + width/2 - 40, y - 75, "影杀剑诀!", new Color(255, 100, 100)));
                        world.spawnParticle(Particle.createSpecialText(dummyCx - 30, dummyY - 45, "「影杀剑诀」", new Color(255, 50, 50)));
                    }
                }
            }
        } else if (skillState == State.SKILL7) { // O (万剑归宗) - 归宗剑诀
            // J_any -> H -> K_PARRY -> O
            if (size >= 3) {
                HitRecord hKP = hitHistory.get(size - 1);
                HitRecord hH = hitHistory.get(size - 2);
                HitRecord hJ = hitHistory.get(size - 3);
                
                if (hKP.skillName.equals("K_PARRY") && hH.skillName.equals("H") && 
                    (hJ.skillName.equals("J1") || hJ.skillName.equals("J2") || hJ.skillName.equals("J3"))) {
                    
                    long diffKPO = now - hKP.frameTime;
                    long diffHKP = hKP.frameTime - hH.frameTime;
                    long diffJH = hH.frameTime - hJ.frameTime;
                    
                    if (diffKPO <= 150 && diffHKP <= 10 && diffJH <= 12) {
                        guizongMatched = true;
                        world.spawnParticle(Particle.createSpecialText(x + width/2 - 40, y - 75, "归宗剑诀!", new Color(255, 215, 0)));
                        world.spawnParticle(Particle.createSpecialText(dummyCx - 30, dummyY - 45, "「归宗剑诀」", new Color(255, 215, 0)));
                    }
                }
            }
        }
    }

    private void resolveRainSwordHit(Dummy dummy, double landX, double landY, int dmg) {
        double dummyCx = dummy.getCenterX(); // 含击退位移
        // 木桩受击盒半宽30 + 剑刃判定半宽15
        if (Math.abs(landX - dummyCx) <= 45) {
            dummy.takeDamage(dmg);
            world.addCombo();
            for (int k = 0; k < 4; k++) {
                world.spawnParticle(Particle.createSpark(landX, landY));
            }
            world.spawnParticle(Particle.createWoodChip(landX, landY));
            boolean isUltimate = (state == State.SKILL7);
            if (isUltimate) {
                addAggregatedDamage(dummy.x + dummy.width / 2 - 10, dummy.y - 15, dmg, true);
            } else {
                world.spawnParticle(Particle.createDamageText(landX - 10, dummy.y - 15, dmg, false));
            }
            // 御剑诀单柄轻顿(1帧)给落剑脆感；万剑归宗群剑齐落重顿(4帧)，配合 max 取值形成持续静止感
            world.triggerScreenShake(isUltimate ? 8 : 4);
            world.triggerHitStop(isUltimate ? 4 : 1);
            if (isUltimate) {
                world.triggerSlowMo(6); // 万剑齐落：每柄落地刷新慢放，群剑下坠如时间凝滞
            }
        } else {
            // 未命中：落地激起尘土
            world.spawnParticle(Particle.createDust(landX, GamePanel.GROUND_Y - 8, ThreadLocalRandom.current().nextBoolean()));
        }
    }

    private void startDodge(Dummy dummy, boolean targetLeftSide) {
        state = State.DODGE;
        attackTimer = 0;
        vx = 0;
        vy = 0;
        dodgeCD = DODGE_CD_MAX;
        invincibleTimer = DODGE_INVINCIBLE_FRAMES;

        dodgeStartX = x;
        dodgeStartY = y;

        double playerCenterX = x + width / 2;
        double dummyCenterX = dummy.x + dummy.width / 2;
        boolean currentlyLeftOfDummy = playerCenterX < dummyCenterX;
        boolean sameSide = targetLeftSide == currentlyLeftOfDummy;
        if (sameSide) {
            // 已在目标侧时做短后撤，保持 Q/E 的方向含义，避免按键像无效输入。
            dodgeTargetX = x + (targetLeftSide ? -120.0 : 120.0);
            dodgeTargetFacingRight = targetLeftSide;
        } else if (targetLeftSide) {
            dodgeTargetX = dummy.x - DODGE_SIDE_GAP;
            dodgeTargetFacingRight = true;
        } else {
            dodgeTargetX = dummy.x + dummy.width - 15;
            dodgeTargetFacingRight = false;
        }
        dodgeTargetX = Math.max(0, Math.min(GamePanel.WIDTH - width, dodgeTargetX));
        dodgeTargetY = depthY - height;

        keyDodgeLeft = false;
        keyDodgeRight = false;

        spawnCastLabel(35, 45, targetLeftSide ? "左闪!" : "右闪!", new Color(130, 220, 255));
        SoundManager.playSound("omni");
    }

    private void updateDodge() {
        attackTimer++;
        double t = Math.min(1.0, (double) attackTimer / DODGE_DURATION);
        double eased = t * t * (3.0 - 2.0 * t);

        x = dodgeStartX + (dodgeTargetX - dodgeStartX) * eased;
        y = dodgeStartY + (dodgeTargetY - dodgeStartY) * eased;
        facingRight = dodgeTargetFacingRight;

        if (attackTimer == 1 || attackTimer == 5 || attackTimer == 9) {
            addDodgeShadow();
        }

        if (attackTimer >= DODGE_DURATION) {
            x = dodgeTargetX;
            y = dodgeTargetY;
            vx = 0;
            vy = 0;
            transitionToRecover(DODGE_RECOVERY_FRAMES);
        }
    }

    private void addDodgeShadow() {
        ShadowFrame sf = new ShadowFrame();
        sf.x = x;
        sf.y = y;
        sf.facingRight = facingRight;
        sf.alpha = 0.35f;
        sf.scaleX = 1.12;
        sf.scaleY = 0.92;
        sf.bobY = 0;
        sf.tiltAngle = (facingRight ? 1 : -1) * Math.toRadians(12.0);
        sf.swordAngle = Math.toRadians(35.0);
        sf.isAwakened = isAwakened();
        sf.isOnBack = true; // 闪身时剑在背上
        sf.runTimerVal = runTimer;
        sf.state = state;
        sf.attackTimerVal = attackTimer;
        synchronized (shadowHistory) {
            shadowHistory.add(sf);
        }
    }

    private void addSkillShadow(double sx, double sy, boolean isAwakened, double swordAngle) {
        ShadowFrame sf = new ShadowFrame();
        sf.x = sx;
        sf.y = sy;
        sf.facingRight = facingRight;
        sf.alpha = 0.4f;
        sf.scaleX = 1.0;
        sf.scaleY = 1.0;
        sf.bobY = 0;
        sf.tiltAngle = 0;
        sf.swordAngle = swordAngle;
        sf.isAwakened = isAwakened;
        sf.isOnBack = false;
        sf.runTimerVal = runTimer;
        sf.state = state;
        sf.attackTimerVal = attackTimer;
        synchronized (shadowHistory) {
            shadowHistory.add(sf);
        }
    }

    private void triggerHitEffects(Dummy dummy, int dmg, boolean isAwakened) {
        double hitX = dummy.x + dummy.width / 2;
        double hitY = dummy.y + dummy.height / 2;
        world.spawnParticle(Particle.createSpark(hitX, hitY));
        world.spawnParticle(Particle.createSpark(hitX + 10, hitY - 10));
        world.spawnParticle(Particle.createDamageText(hitX - 20, dummy.y - 10, dmg, isAwakened));
        // 打击份量按伤害分级：轻击短顿、重击重顿（普攻10→轻，突刺16~24/墨影瞬杀→重）
        int weight = dmg >= 20 ? 3 : (dmg >= 14 ? 2 : 1);
        world.triggerScreenShake(5 + weight * 2);                 // 7 / 9 / 11
        world.triggerHitStop(weight + 1 + (isAwakened ? 1 : 0));  // 2 / 3 / 4 (觉醒 +1)
        boolean hitFromLeft = x + width / 2 < dummy.x + dummy.width / 2;
        dummy.applyKnockback(3.0 + weight * 1.5, hitFromLeft);    // 击退随份量递增（木桩固定时为空操作）
        // 碎屑物理：重击从木桩崩出更多木屑（自带重力回落），份量越大碎屑越多
        int chips = weight + (isAwakened ? 2 : 1);
        for (int i = 0; i < chips; i++) {
            world.spawnParticle(Particle.createWoodChip(hitX + (hitFromLeft ? 8 : -8), hitY - 10));
        }
    }

    private void registerSaberHit(String tag, int dmg) {
        world.addCombo();
        recordHit(tag);
        int rageGain = 12;
        if ("J2".equals(tag)) rageGain = 15;
        else if ("J3".equals(tag)) rageGain = 20;
        else if ("H".equals(tag)) rageGain = 10;
        else if ("I".equals(tag)) rageGain = 15;
        else if ("U".equals(tag)) rageGain = 25;
        else if ("O".equals(tag)) rageGain = 0; // 终结技不加怒气
        
        rage = Math.min(MAX_RAGE, rage + rageGain);
        if (rage >= 100 && !isBerserk) {
            enterBerserk();
        }
    }

    private void updateDaokeBattou(Dummy dummy) {
        boolean isAwakened = isAwakened();
        vx = 0;
        attackTimer++;
        
        if (attackTimer == 1) {
            originalX = x;
            originalY = y;
            double playerCenterX = x + width / 2;
            double dummyCenterX = dummy.x + dummy.width / 2;
            boolean toRight = playerCenterX < dummyCenterX;
            facingRight = toRight; // 立即转向木桩进行拔刀蓄力
            if (toRight) {
                dodgeTargetX = dummy.x - width - 10; // Dashing right to left side of dummy
                dodgeTargetFacingRight = true;
            } else {
                dodgeTargetX = dummy.x + dummy.width + 10; // Dashing left to right side of dummy
                dodgeTargetFacingRight = false;
            }
            dodgeTargetX = Math.max(0, Math.min(GamePanel.WIDTH - width, dodgeTargetX));
        }

        // 帧 12-14：瞬步突进一闪，拖影
        if (attackTimer >= 12 && attackTimer <= 14) {
            double t = (double)(attackTimer - 11) / 3.0;
            x = originalX + (dodgeTargetX - originalX) * t;
            addSkillShadow(x, y, isAwakened, Math.toRadians(0.0));
        }

        // 帧 15：突进斩尽，爆发大弧横闪
        if (attackTimer == 15) {
            x = dodgeTargetX;
            facingRight = dodgeTargetFacingRight;
            
            double cx = x + width / 2;
            double dcx = dummy.x + dummy.width / 2;
            double dist = Math.abs(cx - dcx);
            
            if (dist <= 360.0) {
                int baseDmg = 30;
                int dmg = isAwakened ? (int)(baseDmg * 1.5) : baseDmg;
                dummy.takeDamage(dmg);
                registerSaberHit("U", dmg);
                triggerHitEffects(dummy, dmg, isAwakened);
                
                // 墨色居合横斩刀影
                double startX = originalX + width / 2;
                double startY = originalY + height / 2;
                double endX = x + width / 2;
                double endY = y + height / 2;
                world.spawnParticle(Particle.createInkBrushSlash(startX, startY, endX, endY));
                
                SoundManager.playSound("parry_boom");
                world.triggerScreenShake(10);
                world.triggerHitStop(isAwakened ? 5 : 4);
                
                if (whiteShadowFrame != null) {
                    boolean isSaber = "saber".equals(fighter.id);
                    world.spawnParticle(Particle.createWhiteShadow(originalX + width / 2, originalY + height, whiteShadowFrame, isSaber ? facingRight : !facingRight, width));
                    world.spawnParticle(Particle.createWhiteShadow(x + width / 2, y + height, whiteShadowFrame, isSaber ? !facingRight : facingRight, width));
                }
            }
        }

        if (attackTimer >= 32) {
            transitionToRecover(10);
        }
    }

    private void updateDaokeLiedi(Dummy dummy) {
        vx = 0;
        attackTimer++;
        
        if (attackTimer == 1) {
            originalX = x;
            originalY = y;
            aggregatedDamage = 0;
            double playerCenterX = x + width / 2;
            double dummyCenterX = dummy.x + dummy.width / 2;
            facingRight = playerCenterX < dummyCenterX;
        }
        
        // 腾空起手
        if (attackTimer <= 15) {
            y -= 2.0;
        }
        
        // 重劈砸地
        if (attackTimer == 16) {
            y = depthY - height;
            
            double cx = x + width / 2;
            double dcx = dummy.x + dummy.width / 2;
            double dist = Math.abs(cx - dcx);
            
            if (dist <= 260.0) {
                int dmg = 50; // 终结大招
                dummy.takeDamage(dmg);
                registerSaberHit("O", dmg);
                triggerHitEffects(dummy, dmg, false);
                
                boolean hitFromLeft = cx < dcx;
                dummy.applyKnockback(16.0, hitFromLeft); // 强力击退
                
                // 裂地墨迹与金红火屑
                double impactX = dummy.x + dummy.width / 2;
                double impactY = GamePanel.GROUND_Y - 5;
                for (int i = 0; i < 15; i++) {
                    world.spawnParticle(Particle.createDust(impactX + (hitFromLeft ? i * 15 : -i * 15), impactY, hitFromLeft));
                    world.spawnParticle(new Particle(Particle.Type.SPARK, impactX, impactY, 
                            (hitFromLeft ? 5.0 : -5.0) + java.util.concurrent.ThreadLocalRandom.current().nextDouble(-2, 2), 
                            -java.util.concurrent.ThreadLocalRandom.current().nextDouble(2, 6), 25, new Color(130, 30, 30)));
                }
                world.spawnParticle(Particle.createInkSplash(impactX, GamePanel.GROUND_Y));
                
                SoundManager.playSound("parry_boom");
                world.triggerFlash(150);
                world.triggerScreenShake(18);
                world.triggerHitStop(6);
            }
        }
        
        if (attackTimer > 16 && attackTimer < 50) {
            y = depthY - height;
        }
        
        if (attackTimer >= 50) {
            transitionToRecover(20);
        }
    }

    private void trySkill1(Dummy dummy) {
        boolean isChaining = false;
        if (state == State.SKILL1 || (state == State.RECOVER && lastSkillState == State.SKILL1)) {
            if (chainWindowTimer > 0) {
                isChaining = true;
            }
        }

        if (isChaining) {
            if (skill1Stage == 1) {
                skill1Stage = 2;
            } else if (skill1Stage == 2) {
                skill1Stage = 3;
            } else {
                skill1Stage = 1;
            }
            chainWindowTimer = 0;
        } else {
            skill1Stage = 1;
        }

        double range = moveset.byId("J").range; // 数据驱动：取当前角色 moveset 的 J 射程（替代按 fighter.id 的三元分支）
        if (!canCastOnDummy(dummy, range, true)) {
            rejectSkillCast(range);
            return;
        }
        
        startSkill(State.SKILL1, "J");
        
        String stageName = "";
        if ("swordsman".equals(fighter.id)) {
            if (skill1Stage == 1) {
                stageName = "一叠 · 横扫!";
            } else if (skill1Stage == 2) {
                stageName = "二叠 · 上挑!";
            } else {
                stageName = "三叠 · 突刺!";
            }
        } else {
            if (skill1Stage == 1) {
                stageName = "劈山 · 垂直劈!";
            } else if (skill1Stage == 2) {
                stageName = "斩岳 · 横向扫!";
            } else {
                stageName = "崩裂 · 重下劈!";
            }
        }
        spawnCastLabel(40, 45, stageName, "swordsman".equals(fighter.id) ? new Color(130, 220, 255) : new Color(230, 60, 60));
        SoundManager.playSound("slash");

        // 计算突进目标位置
        double playerCenterX = x + width / 2;
        double dummyCenterX = dummy.x + dummy.width / 2;
        boolean toRight = playerCenterX < dummyCenterX;
        facingRight = toRight; // 立即面向木桩
        if (toRight) {
            dodgeTargetX = dummy.x - width - 10;
            dodgeTargetFacingRight = true;
        } else {
            dodgeTargetX = dummy.x + dummy.width + 10;
            dodgeTargetFacingRight = false;
        }
        dodgeTargetX = Math.max(0, Math.min(GamePanel.WIDTH - width, dodgeTargetX));
        dodgeTargetY = depthY - height;
    }

    private void trySkill2(Dummy dummy) {
        Skill sk = moveset.byId("K");
        if (sk == null || sk.cd > 0) return;
        double range = moveset.byId("K").range; // 数据驱动：取当前角色 moveset 的 K 射程
        if (!canCastOnDummy(dummy, range, false)) {
            rejectSkillCast(range);
            return;
        }
        if ("swordsman".equals(fighter.id)) {
            if (qi < 20) {
                keySkill2 = false;
                qiFlash = 14;
                showHint("内力不足!", Color.RED, 30);
            } else {
                qi -= 20;
                startSkill(State.SKILL2, "K");
                activeSkill = sk;
                sk.cd = sk.cdMax;
                spawnCastLabel(50, 45, "太极化万物!", new Color(150, 255, 180));
                SoundManager.playSound("slash");
            }
        } else { // Daoke: 铁山式
            if (rage < 15) {
                keySkill2 = false;
                showHint("怒气不足!", Color.RED, 30);
            } else {
                rage -= 15;
                startSkill(State.SKILL2, "K");
                activeSkill = sk;
                sk.cd = sk.cdMax;
                spawnCastLabel(50, 45, "铁山式 · 防反!", new Color(230, 60, 60));
                SoundManager.playSound("parry");
            }
        }
    }

    // 剑罡·崩（转）：中近距剑气震爆。耗内力15、CD 180帧、命中回剑意12。
    private void trySkill8(Dummy dummy) {
        Skill sk = moveset.byId("I"); // 刀客崩刀
        if (sk == null) sk = moveset.byId("P"); // 剑客剑罡崩
        if (sk == null || sk.cd > 0) return;
        
        double range = sk.range;
        if (!canCastOnDummy(dummy, range, false)) {
            rejectSkillCast(range);
            return;
        }
        
        facingRight = (x + width / 2) < (dummy.x + dummy.width / 2);
        
        if ("swordsman".equals(fighter.id)) {
            if (qi < 15) {
                keySkill8 = false;
                qiFlash = 14;
                showHint("内力不足!", Color.RED, 30);
            } else {
                qi -= 15;
                startSkill(State.SKILL8, sk.id);
                activeSkill = sk;
                sk.cd = sk.cdMax;
                spawnCastLabel(45, 45, "剑罡·崩!", new Color(150, 220, 255));
                SoundManager.playSound("slash");
            }
        } else { // Daoke: 崩刀
            if (rage < 20) {
                keySkill8 = false;
                showHint("怒气不足!", Color.RED, 30);
            } else {
                rage -= 20;
                startSkill(State.SKILL8, sk.id);
                activeSkill = sk;
                sk.cd = sk.cdMax;
                sk.withEffect((p, d, w, awk) -> performDaokeBengdao(d, awk));
                spawnCastLabel(45, 45, "崩刀 · 撩起!", new Color(230, 60, 60));
                SoundManager.playSound("slash");
            }
        }
    }

    private void performSkill8(Dummy dummy, boolean isAwakened) {
        double centerX = x + width / 2;
        double centerY = y + height / 2;
        // 剑气震爆环：复用 SLASH_ARC 圆环（slashType=3），无需新素材
        Particle ring = new Particle(Particle.Type.SLASH_ARC, centerX - 90, centerY - 45, 0, 0, 12, Color.WHITE);
        ring.slashType = 3;
        ring.facingRight = facingRight;
        ring.size = 180.0;
        if (isAwakened) ring.color = new Color(40, 40, 45);
        world.spawnParticle(ring);
        world.pushLeavesRadial(centerX, centerY, 14, 200);

        double dummyCenterX = dummy.getCenterX();
        if (Math.abs(centerX - dummyCenterX) < SKILL8_CAST_RANGE + 20) {
            int dmg = isAwakened ? 21 : 14;
            dummy.takeDamage(dmg);
            world.addCombo();
            recordHit("P"); // 归入「转」章法
            swordIntent = Math.min(MAX_SWORD_INTENT, swordIntent + 12);
            triggerHitEffects(dummy, dmg, isAwakened); // 已分级的 hit-stop/震屏/木屑/摆幅/飘字
        }
    }

    private void performDaokeBengdao(Dummy dummy, boolean isAwakened) {
        double cx = x + width / 2;
        double dcx = dummy.x + dummy.width / 2;
        double dist = Math.abs(cx - dcx);
        if (dist <= 200.0) {
            int baseDmg = 20;
            int dmg = isAwakened ? (int)(baseDmg * 1.5) : baseDmg;
            dummy.takeDamage(dmg);
            registerSaberHit("I", dmg);
            triggerHitEffects(dummy, dmg, isAwakened);
            
            boolean hitFromLeft = cx < dcx;
            dummy.applyKnockback(8.0, hitFromLeft);
            
            world.spawnParticle(Particle.createSlashArc(x + width/2, y + height/2, 2, facingRight));
            SoundManager.playSound("omni");
        }
    }

    private void trySkill3(Dummy dummy) {
        if ("saber".equals(fighter.id)) return; // 刀客无 L 键技能
        Skill sk = moveset.byId("L");
        if (sk == null || sk.cd > 0) return;
        if (!canCastOnDummy(dummy, SKILL3_CAST_RANGE, false)) {
            rejectSkillCast(SKILL3_CAST_RANGE);
            return;
        }
        if (qi < 80) {
            keySkill3 = false;
            qiFlash = 14;
            showHint("内力不足!", Color.RED, 30);
        } else {
            qi -= 80;
            startSkill(State.SKILL3, "L");
            sk.cd = sk.cdMax;
            spawnCastLabel(60, 45, "飞影多重瞬斩!", Color.YELLOW);
        }
    }

    private void trySkill4(Dummy dummy) {
        if ("saber".equals(fighter.id)) {
            trySkill8(dummy); // 刀客 I 键为崩刀 (SKILL8)
            return;
        }
        Skill sk = moveset.byId("I");
        if (sk == null || sk.cd > 0) return;
        if (!canCastOnDummy(dummy, SKILL4_CAST_RANGE, false)) {
            rejectSkillCast(SKILL4_CAST_RANGE);
            return;
        }
        if (qi < 40) {
            keySkill4 = false;
            qiFlash = 14;
            showHint("内力不足!", Color.RED, 30);
        } else {
            qi -= 40;
            startSkill(State.SKILL4, "I");
            sk.cd = sk.cdMax;
            spawnCastLabel(50, 45, "墨影瞬杀!", new Color(130, 220, 255));
        }
    }

    private void trySkill5(Dummy dummy) {
        Skill sk = moveset.byId("U");
        if (sk == null || sk.cd > 0) return;
        double range = moveset.byId("U").range; // 数据驱动：取当前角色 moveset 的 U 射程
        if (!canCastOnDummy(dummy, range, false)) {
            rejectSkillCast(range);
            return;
        }
        if ("swordsman".equals(fighter.id)) {
            if (qi < 40) {
                keySkill5 = false;
                qiFlash = 14;
                showHint("内力不足!", Color.RED, 30);
            } else {
                qi -= 40;
                yingshaMatched = false;
                checkComboRoutinesOnCast(State.SKILL5, dummy);
                int baseSwords = 6;
                if (swordIntent >= 50) {
                    swordIntent -= 30;
                    skill5MaxSwords = 8;
                } else {
                    skill5MaxSwords = 6;
                }
                if (yingshaMatched) {
                    skill5MaxSwords += 2;
                }
                
                startSkill(State.SKILL5, "U");
                sk.cd = sk.cdMax;
                spawnCastLabel(40, 45, "御剑诀!", new Color(150, 220, 255));
                recordHit("U");
            }
        } else { // Daoke: 拔刀·一闪
            if (rage < 25) {
                keySkill5 = false;
                showHint("怒气不足!", Color.RED, 30);
            } else {
                rage -= 25;
                startSkill(State.SKILL5, "U");
                activeSkill = sk;
                sk.cd = sk.cdMax;
                spawnCastLabel(40, 45, "拔刀·一闪!", new Color(230, 60, 60));
                SoundManager.playSound("omni");
            }
        }
    }

    private void trySkill6(Dummy dummy) {
        Skill sk = moveset.byId("H");
        if (sk == null || sk.cd > 0) return;
        double range = 240.0;
        if (!canCastOnDummy(dummy, range, false)) {
            rejectSkillCast(range);
            return;
        }
        if ("swordsman".equals(fighter.id)) {
            if (qi < 10) {
                keySkill6 = false;
                qiFlash = 14;
                showHint("内力不足!", Color.RED, 30);
            } else {
                qi -= 10;
                startSkill(State.SKILL6, "H");
                sk.cd = sk.cdMax;
                spawnCastLabel(50, 45, "踏雪穿花步!", new Color(200, 255, 230));
                SoundManager.playSound("slash");
                
                double playerCenterX = x + width / 2;
                double dummyCenterX = dummy.x + dummy.width / 2;
                boolean toRight = playerCenterX < dummyCenterX;
                facingRight = toRight;
                dodgeTargetX = x + (toRight ? 90.0 : -90.0);
                if (toRight) {
                    if (dodgeTargetX > dummy.x - width/2) {
                        dodgeTargetX = dummy.x - width/2;
                    }
                } else {
                    if (dodgeTargetX < dummy.x + dummy.width - width/2) {
                        dodgeTargetX = dummy.x + dummy.width - width/2;
                    }
                }
                dodgeTargetX = Math.max(0, Math.min(GamePanel.WIDTH - width, dodgeTargetX));
                dodgeTargetY = y;
            }
        } else { // Daoke: 碾步
            if (rage < 10) {
                keySkill6 = false;
                showHint("怒气不足!", Color.RED, 30);
            } else {
                rage -= 10;
                startSkill(State.SKILL6, "H");
                sk.cd = sk.cdMax;
                spawnCastLabel(50, 45, "碾步 · 拖地斩!", new Color(230, 60, 60));
                SoundManager.playSound("slash");
                
                double playerCenterX = x + width / 2;
                double dummyCenterX = dummy.x + dummy.width / 2;
                boolean toRight = playerCenterX < dummyCenterX;
                facingRight = toRight;
                dodgeTargetX = x + (toRight ? 110.0 : -110.0);
                if (toRight) {
                    if (dodgeTargetX > dummy.x - width/2) {
                        dodgeTargetX = dummy.x - width/2;
                    }
                } else {
                    if (dodgeTargetX < dummy.x + dummy.width - width/2) {
                        dodgeTargetX = dummy.x + dummy.width - width/2;
                    }
                }
                dodgeTargetX = Math.max(0, Math.min(GamePanel.WIDTH - width, dodgeTargetX));
                dodgeTargetY = y;
            }
        }
    }

    private void trySkill7(Dummy dummy) {
        Skill sk = moveset.byId("O");
        if (sk == null || sk.cd > 0) return;
        double range = 220.0;
        if (!canCastOnDummy(dummy, range, false)) {
            rejectSkillCast(range);
            return;
        }
        if ("swordsman".equals(fighter.id)) {
            if (swordIntent < 100 || world.getComboCount() < 15) {
                keySkill7 = false;
                showHint("条件不足!", Color.RED, 40);
                return;
            }
            guizongMatched = false;
            checkComboRoutinesOnCast(State.SKILL7, dummy);
            swordIntent = 0;
            startSkill(State.SKILL7, "O");
            sk.cd = sk.cdMax;
            spawnCastLabel(60, 45, "万剑归宗!", Color.YELLOW);
            SoundManager.playSound("omni");
            recordHit("O");
            
            originalX = x;
            originalY = y;
        } else { // Daoke: 裂地斩
            if (!isBerserk && rage < 100) {
                keySkill7 = false;
                showHint("怒气不足!", Color.RED, 40);
                return;
            }
            rage = 0;
            isBerserk = false;
            startSkill(State.SKILL7, "O");
            sk.cd = sk.cdMax;
            spawnCastLabel(60, 45, "裂地斩 · 终结!", new Color(230, 40, 40));
            SoundManager.playSound("parry_boom");
            
            originalX = x;
            originalY = y;
        }
    }

    private void tryDodge(Dummy dummy) {
        if (dodgeCD > 0) {
            keyDodgeLeft = false;
            keyDodgeRight = false;
            return;
        }
        if (!canCastOnDummy(dummy, DODGE_CAST_RANGE, false)) {
            rejectDodgeCast();
            return;
        }
        startDodge(dummy, keyDodgeLeft);
    }

    private boolean canCastOnDummy(Dummy dummy, double range, boolean requireFacing) {
        double playerCenterX = x + width / 2;
        double dummyCenterX = dummy.x + dummy.width / 2;
        double dx = dummyCenterX - playerCenterX;
        if (Math.abs(dx) > range) {
            return false;
        }
        if (requireFacing && ((dx > 0 && !facingRight) || (dx < 0 && facingRight))) {
            return false;
        }
        return true;
    }

    // 节流地弹出招式名飘字：快速连段时同位重复飘字会糊成一团，窗口内只保留最新一条
    private void spawnCastLabel(double offsetX, double aboveY, String text, Color color) {
        if (castLabelCooldown > 0 && text.equals(lastCastLabelText)) return;
        world.spawnParticle(Particle.createSpecialText(x + width / 2 - offsetX, y - aboveY, text, color));
        lastCastLabelText = text;
        castLabelCooldown = 18;
    }

    // 节流地弹出一条施放失败提示：冷却窗口内重复触发不再新增飘字（防重影），仅静默忽略
    private boolean showHint(String text, Color color, double offsetX) {
        if (hintCooldown > 0) return false;
        world.spawnParticle(Particle.createSpecialText(x + width / 2 - offsetX, y - 45, text, color));
        SoundManager.playSound("qi_empty");
        hintCooldown = 45;
        return true;
    }

    private void rejectSkillCast(double range) {
        keySkill1 = false;
        keySkill2 = false;
        keySkill3 = false;
        keySkill4 = false;
        keySkill5 = false;
        keySkill6 = false;
        keySkill7 = false;
        if (hintCooldown > 0) return;
        world.spawnParticle(Particle.createSpecialText(x + width / 2 - 45, y - 45, "距离太远!", Color.RED));
        world.spawnParticle(Particle.createSpecialText(x + width / 2 - 55, y - 72, "需进入" + (int) range + "步范围", Color.LIGHT_GRAY));
        SoundManager.playSound("qi_empty");
        hintCooldown = 45;
    }

    private void rejectDodgeCast() {
        keyDodgeLeft = false;
        keyDodgeRight = false;
        if (hintCooldown > 0) return;
        world.spawnParticle(Particle.createSpecialText(x + width / 2 - 45, y - 45, "距离太远!", Color.RED));
        SoundManager.playSound("qi_empty");
        hintCooldown = 45;
    }

    public boolean isInvincible() {
        return invincibleTimer > 0 || state == State.DODGE || state == State.SKILL3 || state == State.SKILL4;
    }

    // 独占武功一：旋风连斩（转圈圈）判定
    private void performSkill1(Dummy dummy, boolean isAwakened) {
        double centerX = x + width / 2;
        double centerY = y + height / 2;
        int radius = isAwakened ? 160 : 130;

        SoundManager.playSound("slash"); // 旋风斩音效

        // 环形风压吹散落叶
        world.pushLeavesRadial(centerX, centerY, 16, radius);

        // 生成环形剑气：围绕角色一圈的墨痕/剑弧
        int sparkCount = isAwakened ? 12 : 8;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int i = 0; i < sparkCount; i++) {
            double angle = i * (Math.PI * 2.0 / sparkCount);
            double sx = centerX + Math.cos(angle) * (radius * 0.7);
            double sy = centerY + Math.sin(angle) * (radius * 0.4);
            world.spawnParticle(Particle.createSpark(sx, sy));
            // 环形墨滴
            if (i % 2 == 0) {
                world.spawnParticle(Particle.createInkDrop(sx, sy));
            }
        }
        // 生成圆形斩击光环
        Particle pRing = new Particle(Particle.Type.SLASH_ARC, centerX - radius, centerY - radius * 0.5, 0, 0, 12, Color.WHITE);
        pRing.slashType = 3; // 使用突刺重击的圆环效果
        pRing.facingRight = true;
        pRing.size = radius * 2.0;
        if (isAwakened) {
            pRing.color = new Color(40, 40, 45);
        }
        world.spawnParticle(pRing);

        // 圆形范围碰撞判定（以角色为中心）
        double dummyCenterX = dummy.x + dummy.width / 2;
        double dummyCenterY = dummy.y + dummy.height / 2;
        double dist = Math.hypot(centerX - dummyCenterX, centerY - dummyCenterY);

        if (dist < radius) {
            int dmg = isAwakened ? 12 : 8; // 单段伤害略低，但3段总伤害更高
            dummy.takeDamage(dmg);
            world.addCombo();
            
            // 旋风斩击中回复内力值
            qi = Math.min(MAX_QI, qi + 8);
            
            // 粒子反馈
            double hitX = dummyCenterX;
            double hitY = dummyCenterY - 20;
            for (int i = 0; i < 4; i++) {
                world.spawnParticle(Particle.createSpark(hitX, hitY));
                world.spawnParticle(Particle.createInkDrop(hitX, hitY));
            }
            world.spawnParticle(Particle.createDamageText(hitX - 20, dummy.y - 10, dmg, isAwakened));
            world.triggerScreenShake(5);
            world.triggerHitStop(isAwakened ? 2 : 1);
            boolean hitFromLeft = centerX < dummyCenterX;
            dummy.applyKnockback(2.0, hitFromLeft);
        }
    }

    // 独占武功二：太极化万物 判定
    private void performSkill2(Dummy dummy, boolean isAwakened) {
        double centerX = x + width / 2;
        double centerY = y + height - 10;
        
        // 扫叶风压效果
        world.pushLeavesRadial(centerX, centerY, 18, 250);
        
        // 召唤太极八卦印记
        world.spawnParticle(Particle.createTaijiSymbol(centerX, centerY));

        // 水平范围碰撞 (距离检测，使用水平差值，防止玩家在空中时高度差导致不命中)
        double dummyCenterX = dummy.getCenterX();
        double dummyCenterY = dummy.y + dummy.height / 2.0;
        double dx = Math.abs(centerX - dummyCenterX);

        if (dx < 260) {
            // 连续 K 技能命中重置 I 技能(墨影瞬杀)冷却
            Skill iSkill = moveset.byId("I");
            iSkill.cd = 0;
            onSkillReady(iSkill);
            world.spawnParticle(Particle.createSpecialText(x + width / 2 - 40, y - 72, "瞬杀刷新!", Color.CYAN));

            int dmg = isAwakened ? 27 : 18;
            dummy.takeDamage(dmg);
            world.addCombo();
            recordHit("K");
            
            // 产生青色太极爆裂粒子
            ThreadLocalRandom r = ThreadLocalRandom.current();
            for (int i = 0; i < 10; i++) {
                double vx = (r.nextDouble() - 0.5) * 10;
                double vy = (r.nextDouble() - 0.5) * 10;
                Particle p = new Particle(Particle.Type.SPARK, dummyCenterX, dummyCenterY - 20, vx, vy, 20, isAwakened ? new Color(50, 50, 55) : new Color(230, 230, 235));
                world.spawnParticle(p);
                world.spawnParticle(Particle.createInkDrop(dummyCenterX, dummyCenterY - 20));
            }
            world.spawnParticle(Particle.createDamageText(dummyCenterX - 20, dummy.y - 10, dmg, true));
            world.triggerScreenShake(10);
            world.triggerHitStop(isAwakened ? 4 : 3);
            boolean hitFromLeft = x + width / 2 < dummy.x + dummy.width / 2;
            dummy.applyKnockback(10.0, hitFromLeft);
            // 太极爆裂在脚下生成地面裂纹
            world.spawnParticle(Particle.createGroundCrack(centerX, GamePanel.GROUND_Y));
        }
    }

    private void performSaberSkill2(Dummy dummy, boolean isAwakened) {
        double centerX = x + width / 2;
        double centerY = y + height / 2;
        double dummyCenterX = dummy.getCenterX();
        double dist = Math.abs(centerX - dummyCenterX);
        if (dist <= 200.0) {
            int baseDmg = 12;
            int dmg = isAwakened ? (int)(baseDmg * 1.5) : baseDmg;
            dummy.takeDamage(dmg);
            registerSaberHit("K", dmg);
            triggerHitEffects(dummy, dmg, isAwakened);
            
            boolean hitFromLeft = centerX < dummyCenterX;
            dummy.applyKnockback(12.0, hitFromLeft);
            
            world.spawnParticle(Particle.createSlashArc(x + width/2, y + height/2, 2, facingRight));
            SoundManager.playSound("hit");
            world.triggerScreenShake(8);
        }
    }

    // 终极武功三：飞影多重打击瞬移判定 (Omnislash Strike 14连斩)
    private void performOmniStrike(Dummy dummy, int strikeNum, boolean isAwakened) {
        double targetX = x;
        double targetY = y;
        boolean targetFacing = facingRight;

        // 围绕木桩上下左右各个点瞬移 (共 skill3MaxStrikes 次击打)
        int positionIndex = (strikeNum - 1) % 8; // 8个位置点循环
        
        // 动态设置动作类型 (0 = 横扫, 1 = 斜劈, 2 = 下砸)
        if (positionIndex == 0 || positionIndex == 1) {
            this.skill3ActionType = 0; // 左/右侧中段 -> 横扫
        } else if (positionIndex >= 2 && positionIndex <= 5) {
            this.skill3ActionType = 1; // 斜下角/斜上角 -> 斜劈
        } else {
            this.skill3ActionType = 2; // 极高点 -> 下砸
        }
        if (strikeNum == skill3MaxStrikes) {
            this.skill3ActionType = 2; // 最终下砸击 -> 纵向斩击
        }
        
        switch (positionIndex) {
            case 0: // 左侧中段
                targetX = dummy.x - 90;
                targetY = dummy.y + 20;
                targetFacing = true;
                break;
            case 1: // 右侧中段
                targetX = dummy.x + dummy.width - 10;
                targetY = dummy.y + 10;
                targetFacing = false;
                break;
            case 2: // 左上角斜插
                targetX = dummy.x - 70;
                targetY = dummy.y - 50;
                targetFacing = true;
                break;
            case 3: // 右上角斜插
                targetX = dummy.x + dummy.width - 20;
                targetY = dummy.y - 50;
                targetFacing = false;
                break;
            case 4: // 左侧下段
                targetX = dummy.x - 90;
                targetY = dummy.y + 60;
                targetFacing = true;
                break;
            case 5: // 右侧下段
                targetX = dummy.x + dummy.width - 10;
                targetY = dummy.y + 60;
                targetFacing = false;
                break;
            case 6: // 左侧极高点
                targetX = dummy.x - 60;
                targetY = dummy.y - 100;
                targetFacing = true;
                break;
            case 7: // 右侧极高点
                targetX = dummy.x + dummy.width - 10;
                targetY = dummy.y - 100;
                targetFacing = false;
                break;
        }

        // 第 skill3MaxStrikes 连击为终结打击，从正上方砸落
        if (strikeNum == skill3MaxStrikes) {
            targetX = dummy.x + (dummy.width - width) / 2;
            targetY = dummy.y - 120;
            targetFacing = ThreadLocalRandom.current().nextBoolean();
        }

        // 更新位置和朝向
        this.x = targetX;
        this.y = targetY;
        this.facingRight = targetFacing;

        // 播放飞影割空音效
        SoundManager.playSound("omni");

        // 计算基础与觉醒伤害
        int baseDmg = (strikeNum == skill3MaxStrikes) ? 22 : 12;
        int dmg = isAwakened ? (int) (baseDmg * 1.5) : baseDmg;
        dummy.takeDamage(dmg);
        world.addCombo();

        // 扫叶风压与终结音爆
        world.pushLeavesRadial(dummy.x + dummy.width / 2, dummy.y + dummy.height / 2, strikeNum == skill3MaxStrikes ? 25 : 12, strikeNum == skill3MaxStrikes ? 260 : 160);
        if (strikeNum == skill3MaxStrikes) {
            SoundManager.playSound("parry_boom");
        }

        // 产生刀光连线
        double px = x + width / 2;
        double py = y + height / 2;
        double dx = dummy.x + dummy.width / 2;
        double dy = dummy.y + dummy.height / 2;
        Particle pLine = Particle.createSlashLine(px, py, dx, dy);
        if (isAwakened) {
            pLine.color = new Color(40, 40, 45); // 墨灰色轨迹线
        }
        world.spawnParticle(pLine);

        // 受击粒子
        for (int i = 0; i < 5; i++) {
            world.spawnParticle(Particle.createSpark(dx, dy - 20));
            world.spawnParticle(Particle.createWoodChip(dx, dy - 20));
        }
        addAggregatedDamage(dx - 10, dummy.y - 15, dmg, strikeNum == skill3MaxStrikes || isAwakened);

        // 屏幕震动 (最后一击震动最大)
        world.triggerScreenShake(strikeNum == skill3MaxStrikes ? 20 : 7);
        // 收尾一击大幅加重顿挫，给"14连斩终结"应有的份量（普通7帧/觉醒9帧）
        world.triggerHitStop(strikeNum == skill3MaxStrikes ? (isAwakened ? 9 : 7) : (isAwakened ? 2 : 1));
        if (strikeNum == skill3MaxStrikes) {
            world.triggerSlowMo(10); // 终结一击：冻结后接一段半速收势，电影感余韵
        }
        // 飞影斩连击期间钉住木桩不击退，但强化震颤
        dummy.shakeTime = Math.min(dummy.shakeTime + 3, 30);

        // 手动添加残影
        ShadowFrame sf = new ShadowFrame();
        sf.x = x;
        sf.y = y;
        sf.facingRight = facingRight;
        sf.alpha = 0.42f;
        sf.scaleX = 1.35;
        sf.scaleY = 0.75;
        sf.bobY = (strikeNum == skill3MaxStrikes) ? -15 : 0;
        sf.tiltAngle = (facingRight ? 1 : -1) * Math.toRadians(25.0);
        sf.swordAngle = Math.toRadians(45.0);
        sf.isAwakened = isAwakened;
        sf.isOnBack = false; // 飞影斩为拔剑状态
        sf.runTimerVal = runTimer;
        sf.state = state;
        sf.attackTimerVal = attackTimer;
        sf.skill3ActionType = this.skill3ActionType;
        synchronized (shadowHistory) {
            shadowHistory.add(sf);
        }

    }

    private void updateShadows(boolean isAwakened) {
        synchronized (shadowHistory) {
            // 沧海横流 (SKILL1) 和 太极化万物 (SKILL2) 生成残影
            if (state == State.SKILL1 || state == State.SKILL2) {
                if (attackTimer % 3 == 0) {
                    ShadowFrame sf = new ShadowFrame();
                    sf.x = x;
                    sf.y = y;
                    sf.facingRight = facingRight;
                    sf.alpha = 0.5f;
                    sf.isAwakened = isAwakened;
                    sf.runTimerVal = runTimer;
                    sf.state = state;
                    sf.attackTimerVal = attackTimer;
                    sf.skill3ActionType = this.skill3ActionType;
                    
                    if (state == State.SKILL1) {
                        sf.tiltAngle = (facingRight ? 1 : -1) * Math.toRadians(20.0);
                        sf.scaleX = 1.25;
                        sf.scaleY = 0.8;
                        sf.bobY = getSkill1VisualOffsetY(attackTimer);
                        sf.swordAngle = getSwordAngleForState(State.SKILL1, attackTimer);
                    } else {
                        sf.tiltAngle = 0;
                        sf.scaleX = 0.95;
                        sf.scaleY = 1.05;
                        sf.bobY = 0;
                        sf.swordAngle = getSwordAngleForState(State.SKILL2, attackTimer);
                    }
                    sf.isOnBack = false;
                    shadowHistory.add(sf);
                }
            }
            
            // 飞影斩 (SKILL3) 在每一次瞬击的关键帧（劈砍与收招）生成水墨剪影
            if (state == State.SKILL3) {
                int subFrame = attackTimer % SKILL3_STRIKE_INTERVAL;
                if (subFrame == 3 || subFrame == 7) {
                    ShadowFrame sf = new ShadowFrame();
                    sf.x = x;
                    sf.y = y;
                    sf.facingRight = facingRight;
                    sf.alpha = 0.55f; // 稍显眼一点的水墨残影
                    sf.scaleX = 1.35;
                    sf.scaleY = 0.75;
                    sf.bobY = -15;
                    sf.tiltAngle = (facingRight ? 1 : -1) * Math.toRadians(25.0);
                    sf.isAwakened = isAwakened;
                    sf.runTimerVal = runTimer;
                    sf.state = state;
                    sf.attackTimerVal = attackTimer;
                    sf.skill3ActionType = this.skill3ActionType;
                    sf.isOnBack = false;
                    shadowHistory.add(sf);
                }
            }

            // 递减残影透明度并移除
            for (int i = shadowHistory.size() - 1; i >= 0; i--) {
                ShadowFrame sf = shadowHistory.get(i);
                
                // 技能 I (State.SKILL4) 中途残影按照从起点到终点位置先后顺序淡出
                if (sf.state == State.SKILL4) {
                    if (state == State.SKILL4) {
                        int delay = sf.attackTimerVal - 2; // 根据生成帧(2-12)计算延迟偏移量
                        if (attackTimer < 13 + delay) {
                            // 若当前技能释放帧尚未到达该残影起效的时间，则保留初始透明度暂不淡出
                            continue;
                        }
                    }
                }
                
                double decayRate = sf.decayRate >= 0 ? sf.decayRate : ((state == State.SKILL3) ? 0.05 : 0.07); // 飞影斩消退较慢，增加视觉残留
                sf.alpha -= decayRate;
                if (sf.alpha < 0) {
                    sf.alpha = 0.0f;
                }
                if (sf.alpha <= 0) {
                    shadowHistory.remove(i);
                }
            }
        }
    }

    /**
     * 计算并更新剑尖世界坐标，在挥剑阶段生成墨痕拖尾。
     */
    private void updateSwordTip(boolean isAwakened) {
        calcSwordTipWorld();
        // 沧海横流挥剑阶段生成剑气拖尾
        if (tipValid && state == State.SKILL1 && attackTimer >= 5 && attackTimer <= 12) {
            world.spawnParticle(Particle.createInkTrail(prevTipX, prevTipY, currTipX, currTipY, isAwakened));
        }
        prevTipX = currTipX;
        prevTipY = currTipY;
        tipValid = true;
    }

    /**
     * 根据当前姿态参数（与 draw() 保持一致）计算剑尖世界坐标。
     * 纯数学计算，不创建 Graphics2D。
     */
    private void calcSwordTipWorld() {
        double bobY = 0;
        double scaleX = 1.0;
        double scaleY = 1.0;
        double tiltAngle = 0;

        if (state == State.RUN) {
            double walkPhase = runTimer * 2.2;
            bobY = Math.sin(walkPhase * 2.0) * 0.5; // 只保留轻微重心起伏，避免像跳步
            scaleX = 1.0;
            scaleY = 1.0;
            tiltAngle = (facingRight ? 1 : -1) * Math.toRadians(2.5); // 倾斜度由 6.0 降至 2.5
        } else if (state == State.IDLE) {
            bobY = Math.sin(runTimer) * 1.5;
            scaleX = 1.0 - Math.cos(runTimer) * 0.015;
            scaleY = 1.0 + Math.cos(runTimer) * 0.015;
        } else if (state == State.SKILL1) {
            bobY = getSkill1VisualOffsetY(attackTimer);
        } else if (state == State.SKILL2) {
            bobY = 2.0;
            scaleX = 0.95;
            scaleY = 1.05;
            tiltAngle = 0;
        } else if (state == State.SKILL3) {
            bobY = -15.0;
            scaleX = 1.35;
            scaleY = 0.75;
            tiltAngle = (facingRight ? 1 : -1) * Math.toRadians(25.0);
        } else if (state == State.SKILL5) {
            bobY = -4.0;
            scaleX = 0.95;
            scaleY = 1.08;
            tiltAngle = 0;
        } else if (state == State.DODGE) {
            double phase = Math.min(1.0, (double) attackTimer / DODGE_DURATION);
            bobY = -4.0 - Math.sin(phase * Math.PI) * 8.0;
            scaleX = 1.18;
            scaleY = 0.82;
            tiltAngle = (facingRight ? 1 : -1) * Math.toRadians(14.0);
        } else if (state == State.RECOVER) {
            tiltAngle = (facingRight ? 1 : -1) * Math.toRadians(6.0);
        }

        double swordAngle = getSwordAngleForState(state, attackTimer);
        double bladeLength = 65;
        double hx = -15;
        double hy = -height * 0.45;
        double flipScale = facingRight ? 1.0 : -1.0;

        // 剑尖在局部坐标系中为 (-bladeLength, 0)
        double tipLocalX = -bladeLength;
        double tipLocalY = 0;

        // 先经过 swordAngle 旋转 + (hx, hy) 平移
        double tipX1 = tipLocalX * Math.cos(swordAngle) - tipLocalY * Math.sin(swordAngle) + hx;
        double tipY1 = tipLocalX * Math.sin(swordAngle) + tipLocalY * Math.cos(swordAngle) + hy;

        // 再经过 tiltAngle 旋转 + 缩放
        double tipX2 = (tipX1 * Math.cos(tiltAngle) - tipY1 * Math.sin(tiltAngle)) * flipScale * scaleX;
        double tipY2 = (tipX1 * Math.sin(tiltAngle) + tipY1 * Math.cos(tiltAngle)) * scaleY;

        // 最后加上角色中心世界坐标
        currTipX = x + width / 2 + tipX2;
        currTipY = y + height + tipY2;
    }

    private double getSwordAngleForState(State curState, int timer) {
        switch (curState) {
            case IDLE:
                return Math.toRadians(35.0);
            case RUN:
                return Math.toRadians(35.0) + Math.sin(runTimer * 2.0) * Math.toRadians(12.0);
            case SKILL1: // 沧海横流
                if (timer <= 5) {
                    return Math.toRadians(-120.0);
                } else if (timer <= 12) {
                    double ratio = (timer - 5) / 7.0;
                    return Math.toRadians(-120.0 + ratio * 165.0);
                } else {
                    return Math.toRadians(45.0);
                }
            case SKILL2: // 太极化万物
                if (timer <= 9) {
                    return Math.toRadians(-90.0);
                } else if (timer <= 18) {
                    return Math.toRadians(-90.0) - (timer - 9) * Math.toRadians(40.0);
                } else {
                    return Math.toRadians(35.0);
                }
            case SKILL3: // 飞影连击
                int subFrame = timer % 4;
                if (subFrame == 0 || subFrame == 1) {
                    return Math.toRadians(45.0);
                } else {
                    return Math.toRadians(-135.0);
                }
            case SKILL5: // 御剑诀：举剑引动天剑，出剑阶段平举
                return timer <= SKILL5_FIRST_SWORD_FRAME ? Math.toRadians(-110.0) : Math.toRadians(-80.0);
            case DODGE:
                return Math.toRadians(20.0);
            case RECOVER:
                return Math.toRadians(60.0);
            default:
                return Math.toRadians(35.0);
        }
    }

    // 绘制一把发光长剑，武器 and 身体的动作联动
    private void drawSword(Graphics2D g2d, double swordAngle, boolean isAwakened) {
        java.awt.geom.AffineTransform old = g2d.getTransform();
        
        double hx = -15;
        double hy = -height * 0.45;
        g2d.translate(hx, hy);
        g2d.rotate(swordAngle);
        
        // 1. 绘制飘逸剑穗与剑柄
        g2d.setColor(SWORD_HANDLE_COLOR); // 红剑柄布
        g2d.setStroke(SWORD_TRAIL_STROKE);
        g2d.drawLine(15, 0, 0, 0);

        // 2. 黄金剑格
        g2d.setColor(SWORD_GUARD_COLOR);
        g2d.setStroke(SWORD_GUARD_STROKE);
        g2d.drawLine(0, -9, 0, 9);

        // Draw Glowing Blade (剑刃) - constant size
        int bladeLength = 65;

        // 1. glowing blade aura (glow effect) - misty gray for normal, dark ink smoke for awakened
        g2d.setColor(isAwakened ? SWORD_AURA_AWAKENED_COLOR : SWORD_AURA_COLOR);
        g2d.setStroke(SWORD_AURA_STROKE);
        g2d.drawLine(0, 0, -bladeLength, 0);

        // 2. Main Blade
        if (isAwakened) {
            g2d.setColor(SWORD_BLADE_AWAKENED_COLOR); // 墨色剑身
            g2d.setStroke(SWORD_BLADE_STROKE);
        } else {
            g2d.setColor(SWORD_BLADE_COLOR); // 银灰色剑身
            g2d.setStroke(SWORD_BLADE_STROKE);
        }
        g2d.drawLine(0, 0, -bladeLength, 0);
        
        // 3. 白色剑脊高光
        g2d.setColor(Color.WHITE);
        g2d.setStroke(SWORD_HIGHLIGHT_STROKE);
        g2d.drawLine(0, 0, -bladeLength + 2, 0);
        
        g2d.setTransform(old);
    }

    private BufferedImage getActiveSkillFrame(State playerState, int timer, int skill3Action) {
        State checkState = playerState;
        int t = timer;
        if (playerState == State.RECOVER) {
            checkState = lastSkillState;
            t = 999; // 强制使用收招帧（帧2）
        }
        
        if (checkState == State.SKILL1) {
            if (skill1ChainFrames == null) return null;
            int stage = skill1Stage; // 1, 2, or 3
            if (playerState == State.RECOVER) {
                return skill1ChainFrames[(stage - 1) * 3 + 2];
            }
            int subIndex = 0;
            if (stage == 1) {
                if (t <= 6) subIndex = 0;
                else if (t <= 15) subIndex = 1;
                else subIndex = 2;
            } else if (stage == 2) {
                if (t <= 5) subIndex = 0;
                else if (t <= 10) subIndex = 1;
                else subIndex = 2;
            } else { // stage == 3
                if (t <= 6) subIndex = 0;
                else if (t <= 12) subIndex = 1;
                else subIndex = 2;
            }
            int frameIdx = (stage - 1) * 3 + subIndex;
            if (frameIdx >= 0 && frameIdx < skill1ChainFrames.length) {
                return skill1ChainFrames[frameIdx];
            }
            return null;
        }
        if (checkState == State.SKILL2) {
            if (skill2Frames == null) return null;
            if ("saber".equals(fighter.id)) {
                int frameIndex = 0;
                if (playerState == State.RECOVER) {
                    frameIndex = 2; // 反顶收招
                } else {
                    if (t <= 15) frameIndex = 0;      // 举刀架势 (0-15帧)
                    else if (t <= 32) frameIndex = 1; // 硬接受震 (16-32帧)
                    else frameIndex = 2;              // 反顶震开 (33帧以后)
                }
                return skill2Frames[Math.min(frameIndex, skill2Frames.length - 1)];
            }
            int frameIndex = 0;
            if (t <= 15) frameIndex = 0;      // 准备/格挡帧
            else if (t <= 32) frameIndex = 1; // 挥剑/太极 sweep 帧
            else frameIndex = 2;              // 收手帧
            return skill2Frames[frameIndex];
        }
        if (checkState == State.SKILL8) {
            if ("saber".equals(fighter.id)) {
                if (skill4Frames == null) return null;
                int frameIndex = (t <= 6) ? 0 : (t <= 14 ? 1 : 2);
                return skill4Frames[frameIndex];
            }
            // 复用太极帧作占位姿态（预备/发力/收势），待专属帧图出图后替换
            if (skill2Frames == null) return null;
            int frameIndex = (t <= 6) ? 0 : (t <= 14 ? 1 : 2);
            return skill2Frames[frameIndex];
        }
        if (checkState == State.SKILL3) {
            if (skill3Frames == null) return null;
            int subFrame = t % SKILL3_STRIKE_INTERVAL;
            int subIndex = 0;
            if (playerState == State.RECOVER) {
                subIndex = 2;
            } else {
                if (subFrame < 3) subIndex = 0;      // 准备/跃起帧
                else if (subFrame < 7) subIndex = 1; // 劈砍动作帧
                else subIndex = 2;                   // 收招/落地帧
            }
            int frameIndex = skill3Action * 3 + subIndex;
            if (frameIndex >= 0 && frameIndex < skill3Frames.length) {
                return skill3Frames[frameIndex];
            }
            return null;
        }
        if (checkState == State.SKILL4) {
            if (skill4Frames == null) return null;
            int frameIndex = 0;
            if (t <= 1) frameIndex = 0;
            else if (t <= 21) frameIndex = 1;
            else frameIndex = 2;
            return skill4Frames[frameIndex];
        }
        if (checkState == State.SKILL5) {
            if (skill5Frames == null) return null;
            if ("saber".equals(fighter.id)) {
                int frameIndex = 0;
                if (playerState == State.RECOVER) {
                    frameIndex = 5;
                } else {
                    if (t <= 11) frameIndex = 0;
                    else if (t <= 13) frameIndex = 1;
                    else if (t <= 15) frameIndex = 2;
                    else if (t <= 22) frameIndex = 3;
                    else if (t <= 28) frameIndex = 4;
                    else frameIndex = 5;
                }
                frameIndex = Math.min(frameIndex, skill5Frames.length - 1);
                return skill5Frames[frameIndex];
            }
            int frameIndex = 0;
            if (t < SKILL5_FIRST_SWORD_FRAME) frameIndex = 0;
            else if (playerState != State.RECOVER) frameIndex = 1;
            else frameIndex = 2;
            return skill5Frames[frameIndex];
        }
        if (checkState == State.SKILL6) {
            if (skill6Frames == null) return null;
            int frameIndex = 0;
            if (playerState == State.RECOVER) {
                frameIndex = 2;
            } else {
                if (t <= 1) frameIndex = 0;
                else if (t <= 5) frameIndex = 1;
                else frameIndex = 2;
            }
            if (frameIndex >= 0 && frameIndex < skill6Frames.length) {
                return skill6Frames[frameIndex];
            }
            return null;
        }
        if (checkState == State.SKILL7) {
            if (skill7Frames == null) return null;
            if ("saber".equals(fighter.id)) {
                int frameIndex = 0;
                if (playerState == State.RECOVER) {
                    frameIndex = 5;
                } else {
                    if (t <= 8) frameIndex = 0;
                    else if (t <= 15) frameIndex = 1;
                    else if (t <= 17) frameIndex = 2;
                    else if (t <= 28) frameIndex = 3;
                    else if (t <= 40) frameIndex = 4;
                    else frameIndex = 5;
                }
                frameIndex = Math.min(frameIndex, skill7Frames.length - 1);
                return skill7Frames[frameIndex];
            }
            int frameIndex = 0;
            if (playerState == State.RECOVER) {
                frameIndex = 5;
            } else {
                int sheatheF = guizongMatched ? 85 : 75;
                if (t <= 9) frameIndex = 0;
                else if (t <= 18) frameIndex = 1;
                else if (t == 19) frameIndex = 2;
                else if (t < sheatheF) frameIndex = 3;
                else if (t <= sheatheF + 5) frameIndex = 4;
                else frameIndex = 5;
            }
            if (frameIndex >= 0 && frameIndex < skill7Frames.length) {
                return skill7Frames[frameIndex];
            }
            return null;
        }
        return null;
    }

    private void drawCharacterSprite(Graphics2D g, double bobY, double runTimerVal, State playerState, int timer, int skill3Action) {
        // 优先绘制连贯动作帧
        BufferedImage skillFrame = getActiveSkillFrame(playerState, timer, skill3Action);
        if (skillFrame != null) {
            int imgW = skillFrame.getWidth();
            int imgH = skillFrame.getHeight();
            g.drawImage(skillFrame, -imgW / 2, -imgH + (int)bobY, imgW, imgH, null);
            return;
        }

        // 跑动状态下，使用切图切换形式展示左右脚交替交互向前移动效果
        if (playerState == State.RUN) {
            if (runFrames != null && runFrames.length > 0) {
                int frameIndex = ((int)(runTimerVal * 1.5)) % runFrames.length;
                if (frameIndex < 0) frameIndex = (frameIndex % runFrames.length + runFrames.length) % runFrames.length;
                int imgW = runFrames[frameIndex].getWidth();
                int imgH = runFrames[frameIndex].getHeight();
                g.drawImage(runFrames[frameIndex], -imgW / 2, -imgH + (int)bobY, imgW, imgH, null);
                return;
            }
        }

        // 静态/站立状态下，使用专用的待机帧以保持站姿沉稳与优雅，并保持画风与尺度一致
        if (playerState == State.IDLE) {
            if (image != null) {
                int imgW = image.getWidth();
                int imgH = image.getHeight();
                g.drawImage(image, -imgW / 2, -imgH + (int)bobY, imgW, imgH, null);
                return;
            }
        }

        // 闪避/闪身状态下，使用跑动帧的突进姿态（帧0），以保持画风一致
        if (playerState == State.DODGE) {
            if (runFrames != null) {
                int imgW = runFrames[0].getWidth();
                int imgH = runFrames[0].getHeight();
                g.drawImage(runFrames[0], -imgW / 2, -imgH + (int)bobY, imgW, imgH, null);
                return;
            }
        }

        if (image == null) {
            g.setColor(FALLBACK_BODY_COLOR);
            g.fillRect(-width / 2 + 20, -height + (int)bobY, width - 40, height);
            return;
        }

        int imgW = image.getWidth();
        int imgH = image.getHeight();
        
        // 62% for the upper body (head, torso, arms), 38% for the legs
        double splitRatio = 0.62;
        int srcSplitY = (int)(imgH * splitRatio);
        int destSplitY = (int)(height * splitRatio);
        
        int torsoTopY = -height + (int)bobY;
        int torsoBottomY = -height + destSplitY + (int)bobY;
        int legHeight = height - destSplitY;

        // 1. Draw Upper Body (Torso + Head)
        g.drawImage(image,
            -width / 2, torsoTopY, width / 2, torsoBottomY,
            0, 0, imgW, srcSplitY,
            null);

        // 2. Draw Legs
        if (playerState == State.RUN) {
            // 跑动状态：上下半身分离后，再把腿部分成左右两片交替摆动。
            // 这样重心只轻微起伏，移动读感更像迈步而不是整个人跳着前进。
            double walkPhase = runTimerVal * 2.2;
            double leftStride = Math.sin(walkPhase);
            double rightStride = -leftStride;

            if (leftStride >= 0) {
                drawRunningLeg(g, imgW, imgH, srcSplitY, torsoBottomY, legHeight, false, rightStride, false);
                drawRunningLeg(g, imgW, imgH, srcSplitY, torsoBottomY, legHeight, true, leftStride, true);
            } else {
                drawRunningLeg(g, imgW, imgH, srcSplitY, torsoBottomY, legHeight, true, leftStride, false);
                drawRunningLeg(g, imgW, imgH, srcSplitY, torsoBottomY, legHeight, false, rightStride, true);
            }
        } else {
            // Non-running state: static legs
            g.drawImage(image,
                -width / 2, torsoBottomY, width / 2, (int)bobY,
                0, srcSplitY, imgW, imgH,
                null);
        }
    }

    private void drawRunningLeg(Graphics2D g, int imgW, int imgH, int srcSplitY,
                                int torsoBottomY, int legHeight, boolean leftLeg,
                                double stride, boolean frontLeg) {
        int srcMidX = imgW / 2;
        int srcX1 = leftLeg ? 0 : srcMidX;
        int srcX2 = leftLeg ? srcMidX : imgW;
        int destX1 = leftLeg ? -width / 2 : 0;
        int destX2 = leftLeg ? 0 : width / 2;

        double reachX = stride * 9.0;
        double liftY = Math.max(0.0, stride) * 6.0;
        double plantY = Math.max(0.0, -stride) * 1.8;
        double shearX = stride * 0.16;
        double stretchY = 1.0 + Math.max(0.0, -stride) * 0.08;

        java.awt.geom.AffineTransform oldTransform = g.getTransform();
        java.awt.Composite oldComposite = g.getComposite();

        float parentAlpha = 1.0f;
        if (oldComposite instanceof java.awt.AlphaComposite) {
            parentAlpha = ((java.awt.AlphaComposite) oldComposite).getAlpha();
        }
        float legAlpha = frontLeg ? 1.0f : 0.62f;
        g.setComposite(java.awt.AlphaComposite.getInstance(
                java.awt.AlphaComposite.SRC_OVER,
                Math.max(0.0f, Math.min(1.0f, parentAlpha * legAlpha))));

        g.translate(reachX, torsoBottomY - liftY + plantY);
        g.shear(shearX, 0);
        g.scale(1.0 - Math.abs(stride) * 0.04, stretchY);
        g.drawImage(image,
                destX1, 0, destX2, legHeight,
                srcX1, srcSplitY, srcX2, imgH,
                null);

        g.setTransform(oldTransform);
        g.setComposite(oldComposite);
    }

    /** 2.5D 纵深缩放：depthY 越小(越远)缩放越小，最近端为 1.0。 */
    private double depthScaleAt(double dy) {
        double t = (dy - DEPTH_TOP) / (double) (DEPTH_BOTTOM - DEPTH_TOP); // 0=最远, 1=最近
        if (t < 0) t = 0; else if (t > 1) t = 1;
        return DEPTH_SCALE_FAR + t * (1.0 - DEPTH_SCALE_FAR);
    }

    /** 当前纵深缩放（供外部如接地投影使用）。 */
    public double depthScale() { return depthScaleAt(depthY); }

    public void draw(Graphics2D g2d) {
        double bobY = 0;
        double scaleX = 1.0;
        double scaleY = 1.0;
        double tiltAngle = 0;
        double swordAngle = getSwordAngleForState(state, attackTimer);
        boolean isAwakened = isAwakened();

        if (state == State.RUN) {
            double walkPhase = runTimer * 2.2;
            bobY = Math.sin(walkPhase * 2.0) * 0.5; // 只保留轻微重心起伏，避免像跳步
            scaleX = 1.0;
            scaleY = 1.0;
            tiltAngle = (facingRight ? 1 : -1) * Math.toRadians(2.5); // 倾斜度由 6.0 降至 2.5
        } else if (state == State.IDLE) {
            bobY = Math.sin(runTimer) * 1.5;
            scaleX = 1.0 - Math.cos(runTimer) * 0.015;
            scaleY = 1.0 + Math.cos(runTimer) * 0.015;
        } else if (state == State.SKILL1) {
            // 手绘连贯帧已含完整体态，不再叠加挤压/倾斜形变（见连贯性设计稿 根因3）。
            // 仅保留 bobY 这类纯位移以表现重心，scaleX==scaleY 保持等比、tilt 归零。
            bobY = getSkill1VisualOffsetY(attackTimer);
        } else if (state == State.SKILL2) {
            bobY = 2.0;
        } else if (state == State.SKILL3) {
            bobY = -15.0; // 跃起腾空：纯垂直位移，不改变身形比例
        } else if (state == State.SKILL5) {
            // 御剑诀：挺立提气，仅以微小位移表现，不再非等比拉长
            bobY = -4.0;
        } else if (state == State.DODGE) {
            double phase = Math.min(1.0, (double) attackTimer / DODGE_DURATION);
            bobY = -4.0 - Math.sin(phase * Math.PI) * 8.0; // 闪身腾挪用位移弧线表现，身形不压扁
        }

        // 2.5D 纵深缩放：玩家越靠上(远)越小，乘进本体与残影的 scale
        double depthScale = depthScaleAt(depthY);
        scaleX *= depthScale;
        scaleY *= depthScale;

        // 1. 绘制残影历史
        synchronized (shadowHistory) {
            boolean isSaber = ("saber".equals(fighter.id));
            for (ShadowFrame sf : shadowHistory) {
                Graphics2D gShadow = (Graphics2D) g2d.create();
                gShadow.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                gShadow.translate(sf.x + width / 2, sf.y + height);
                gShadow.rotate(sf.tiltAngle);
                // 同本体翻转逻辑：刀客仅在该残影帧绘制招式帧时才反向翻转（跑动/闪身残影沿用常规朝向）。
                double flipScale = sf.facingRight ? 1.0 : -1.0;
                if (isSaber && getActiveSkillFrame(sf.state, sf.attackTimerVal, sf.skill3ActionType) != null) {
                    flipScale = sf.facingRight ? -1.0 : 1.0;
                }
                gShadow.scale(sf.scaleX * flipScale * depthScale, sf.scaleY * depthScale);

                // 移除外置发光武器的绘制，全部改由手绘连贯动作帧图呈现
                /*
                boolean sfShowSword = (sf.state != State.IDLE && sf.state != State.RUN && sf.state != State.DODGE);
                if (sfShowSword) {
                    drawSword(gShadow, sf.swordAngle, sf.isAwakened);
                }
                */

                if (image != null) {
                    float finalAlpha = Math.max(0.0f, Math.min(1.0f, sf.alpha));
                    gShadow.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, finalAlpha));
                    drawCharacterSprite(gShadow, sf.bobY, sf.runTimerVal, sf.state, sf.attackTimerVal, sf.skill3ActionType);
                }
                gShadow.dispose();
            }
        }

        // 2. 绘制本体
        boolean drawBody = true;
        if (state == State.SKILL3) {
            drawBody = true; // 飞影斩期间本体全程可见，展现连贯的水墨动作
        } else if (state == State.SKILL4) {
            // Invisible during the dash phase (frames 2 to 12)
            drawBody = (attackTimer <= 1 || attackTimer >= 13);
        }

        if (drawBody) {
            Graphics2D g2dClone = (Graphics2D) g2d.create();
            g2dClone.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            g2dClone.translate(x + width / 2, y + height);
            g2dClone.rotate(tiltAngle);
            
            // 刀客（saber）美术朝向不一致：招式帧默认朝左、跑动/待机/闪身帧默认朝右。
            // 故仅在“正在绘制招式帧”时才反向翻转；跑动/待机/闪身沿用常规朝向，
            // 否则按 d 向右跑会被错误镜像成朝左（本次修复的 bug）。
            double flipScale = facingRight ? 1.0 : -1.0;
            if ("saber".equals(fighter.id) && getActiveSkillFrame(state, attackTimer, this.skill3ActionType) != null) {
                flipScale = facingRight ? -1.0 : 1.0;
            }
            g2dClone.scale(scaleX * flipScale, scaleY);

            if (image != null) {
                drawCharacterSprite(g2dClone, bobY, runTimer, state, attackTimer, this.skill3ActionType);
            } else {
                g2dClone.setColor(FALLBACK_BODY_COLOR);
                g2dClone.fillRect(-width / 2 + 20, -height + (int)bobY, width - 40, height);
            }

            // 移除外置发光武器的绘制，全部改由手绘连贯动作帧图呈现
            /*
            boolean showSword = (state != State.IDLE && state != State.RUN && state != State.DODGE);
            if (showSword) {
                drawSword(g2dClone, swordAngle, isAwakened);
            }
            */

            g2dClone.dispose();
        }

        if (world.isDebugVisible()) {
            g2d.setColor(Color.WHITE);
            g2d.drawString(state.toString(), (int) x + width / 2 - 20, (int) y - 10);
        }
    }
}
