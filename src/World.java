package src;

/**
 * 游戏世界服务接口，解耦实体与 GamePanel 具体实现。
 * 实体通过此接口申请全局特效、粒子与统计服务，无需依赖中央面板类。
 */
public interface World {
    void spawnParticle(Particle p);
    void triggerScreenShake(int frames);
    void triggerHitStop(int frames);
    void triggerSlowMo(int frames);
    void triggerFlash(int alpha);
    void addCombo();
    void resetCombo();
    int getComboCount();
    void addDamage(int amount);
    void pushLeavesRadial(double x, double y, double maxForce, double range);
    boolean isDebugVisible();
    void triggerTranscendBurst();
}
