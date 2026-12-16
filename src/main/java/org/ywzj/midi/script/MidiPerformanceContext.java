package org.ywzj.midi.script;

import java.util.List;

public class MidiPerformanceContext extends MidiPoseScriptContext {

    private static final int MIN_POSE_HOLD_MS = 1000;
    private int frame;
    private int frameCount;
    private int interval;
    private int hold = -1;
    private int releasedNote = -1;
    private double distance;
    private long nextFrame = Long.MAX_VALUE;
    private long expires = Long.MAX_VALUE;
    private List<Integer> poseNotes;

    /** 按住时保持这一帧，单次触发从显示这一帧起计时。 */
    public void play() {
        start(1, 0, hasNotes() ? -1 : 0);
    }

    /** 按指定间隔播放，最后一帧再保持一段时间。时间单位为毫秒。 */
    public void play(int frames, int interval, int hold) {
        start(Math.max(1, frames), interval, Math.max(0, hold));
    }

    public void loop(int interval) {
        start(-1, interval, -1);
    }

    private void start(int frames, int interval, int hold) {
        this.frame = 0;
        this.frameCount = frames;
        this.interval = Math.max(1, interval);
        this.hold = hold;
        nextFrame = getTick();
        expires = Long.MAX_VALUE;
    }

    public void stop(int hold) {
        nextFrame = Long.MAX_VALUE;
        // 按键期间仍允许脚本立即取消姿势，例如演奏者离琴太远。
        expires = getTick() + Math.max(hasNotes() ? 0 : MIN_POSE_HOLD_MS, hold);
    }

    boolean endsOnRelease() {
        return hold < 0 && expires == Long.MAX_VALUE;
    }

    public boolean isLooping() {
        return frameCount < 0 && nextFrame != Long.MAX_VALUE;
    }

    public int getFrame() {
        return frame;
    }

    public boolean isLastFrame() {
        return frame + 1 == frameCount;
    }

    public boolean hasNotes() {
        return getNotes() != null && !getNotes().isEmpty();
    }

    public int getReleasedNote() {
        return releasedNote;
    }

    public void setReleasedNote(int releasedNote) {
        this.releasedNote = releasedNote;
    }

    public double getDistance() {
        return distance;
    }

    public void setDistance(double distance) {
        this.distance = distance;
    }

    /** 单独指定这一帧触发的模型动作，负数表示不触发。 */
    public void setPoseNote(int note) {
        poseNotes = note < 0 ? List.of() : List.of(note);
    }

    public List<Integer> getPoseNotes() {
        return poseNotes == null ? getNotes() : poseNotes;
    }

    public boolean beginFrame(long now) {
        if (nextFrame > now) {
            return false;
        }
        setTick(nextFrame);
        poseNotes = null;
        return true;
    }

    public void advance(long now) {
        if (isLastFrame()) {
            nextFrame = Long.MAX_VALUE;
            if (hold >= 0) {
                expires = now + Math.max(MIN_POSE_HOLD_MS, hold);
            }
        } else {
            nextFrame += interval;
        }
        frame++;
    }

    public void skipBacklog(long now) {
        if (nextFrame <= now) {
            nextFrame = now + interval;
        }
    }

    public boolean finished(long now) {
        return now >= expires;
    }

}
