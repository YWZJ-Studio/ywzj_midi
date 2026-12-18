package org.ywzj.midi.instrument.player;

import javax.sound.midi.ShortMessage;
import javax.sound.midi.Track;
import java.util.List;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.function.IntPredicate;

final class ConductorDirector {

    static final int CENTER = -1;
    private final int beat;
    private final List<NavigableMap<Long, Sound>> parts;
    private int focus;
    private long focusedAt;

    record Direction(int part, int velocity) {}
    private record Sound(int velocity, long attack) {}

    ConductorDirector(int beat, List<Track> tracks) {
        this.beat = beat;
        parts = tracks.stream().map(ConductorDirector::index).toList();
        reset();
    }

    // 只索引音符变化，查找时无需移动播放游标。力度为 0 的点标记整个声部的休止起点。
    private static NavigableMap<Long, Sound> index(Track track) {
        var changes = new TreeMap<Long, Sound>();
        int[] notes = new int[16 * 128];
        int[] velocities = new int[128];
        int peak = 0;
        long attack = 0;
        for (int i = 0; i < track.size(); i++) {
            var event = track.get(i);
            if (!(event.getMessage() instanceof ShortMessage message)) {
                continue;
            }
            int command = message.getCommand();
            if (command != ShortMessage.NOTE_ON && command != ShortMessage.NOTE_OFF) {
                continue;
            }
            int key = message.getChannel() * 128 + message.getData1();
            int velocity = command == ShortMessage.NOTE_ON ? message.getData2() : 0;
            if (notes[key] == 0 && velocity == 0) {
                continue;
            }
            if (notes[key] > 0) {
                velocities[notes[key]]--;
            }
            notes[key] = velocity;
            if (velocity > 0) {
                velocities[velocity]++;
                attack = event.getTick();
            }
            peak = Math.max(peak, velocity);
            while (peak > 0 && velocities[peak] == 0) {
                peak--;
            }
            changes.put(event.getTick(), new Sound(peak, attack));
        }
        return changes;
    }

    void reset() {
        focus = -2;
        focusedAt = -2L * beat;
    }

    Direction decide(long tick, IntPredicate included) {
        int best = CENTER;
        int bestScore = 0;
        int currentScore = 0;
        int cues = 0;
        int active = 0;
        int peak = 0;
        for (int i = 0; i < parts.size(); i++) {
            if (!included.test(i)) {
                continue;
            }
            var changes = parts.get(i);
            var now = changes.floorEntry(tick);
            boolean silent = now == null || now.getValue().velocity() == 0;
            var next = silent ? changes.higherEntry(tick) : null;
            boolean cue = next != null && next.getKey() - tick <= beat
                    && (now == null || next.getKey() - now.getKey() >= 4L * beat);

            int score;
            int velocity;
            if (cue) {
                cues++;
                velocity = next.getValue().velocity();
                score = velocity + 256;
            } else if (silent) {
                // 短休止保留一拍，避免断奏让手臂反复放下。
                if (now == null || tick - now.getKey() >= beat) {
                    continue;
                }
                var previous = changes.lowerEntry(now.getKey());
                if (previous == null || previous.getValue().velocity() == 0) {
                    continue;
                }
                velocity = previous.getValue().velocity();
                score = Math.max(1, velocity / 2);
            } else {
                velocity = now.getValue().velocity();
                score = velocity;
                if (tick - now.getValue().attack() < beat) {
                    score += 40;
                }
            }
            active++;
            peak = Math.max(peak, velocity);
            if (i == focus) {
                currentScore = score;
            }
            if (score > bestScore) {
                best = i;
                bestScore = score;
            }
        }
        if (active == 0) {
            reset();
            return null;
        }

        // 齐奏预备拍保持到进场后，避免乐手先后落键时逐个追视。
        long held = tick - focusedAt;
        if (cues >= 3 || (focus == CENTER && held < 2L * beat && active > 1)) {
            best = CENTER;
        } else if (currentScore > 0) {
            // 给新进场让出提示，普通换向至少等两拍，且新目标要强出四分之一。
            boolean keepFocus = held < 2L * beat || bestScore * 4 <= currentScore * 5;
            if (held < beat || (cues == 0 && keepFocus)) {
                best = focus;
            }
        }
        if (best != focus) {
            focus = best;
            focusedAt = tick;
        }
        return new Direction(focus, active == 1 ? Math.max(1, peak / 2) : peak);
    }

}
