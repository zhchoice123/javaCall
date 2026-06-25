package src;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 帧驱动技能时间线，将技能的打击帧、结束帧、收招硬直等从硬编码状态机中抽离。
 * 新增常规技能时只需定义时间线并编写对应的 perform 方法，无需修改主状态机 switch。
 */
public class SkillTimeline {
    public final int endFrame;
    public final int recoveryFrames;
    public int cancelWindowFrames = 0; // 收招硬直中允许取消并转入新技能的窗口帧数
    private final Map<Integer, List<String>> events = new HashMap<>();

    public SkillTimeline(int endFrame, int recoveryFrames) {
        this.endFrame = endFrame;
        this.recoveryFrames = recoveryFrames;
    }

    public SkillTimeline(int endFrame, int recoveryFrames, int cancelWindowFrames) {
        this.endFrame = endFrame;
        this.recoveryFrames = recoveryFrames;
        this.cancelWindowFrames = cancelWindowFrames;
    }

    public SkillTimeline addEvent(int frame, String type) {
        events.computeIfAbsent(frame, k -> new ArrayList<>()).add(type);
        return this;
    }

    public List<String> getEvents(int frame) {
        return events.get(frame);
    }

    public boolean hasEvent(int frame) {
        return events.containsKey(frame);
    }
}
