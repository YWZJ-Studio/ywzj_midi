package org.ywzj.midi.gui.waterfall;

import net.minecraft.client.Minecraft;
import org.ywzj.midi.instrument.player.MidiPlayer;

import javax.sound.midi.*;
import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public class WaterfallPlayer extends MidiPlayer {

    private final List<WaterfallNote> waterNotes = new ArrayList<>();
    private volatile long currentTick;
    private volatile long lastStepTime;
    private volatile double currentMsPerTick;
    // 界面线程只提交目标进度，播放线程在事件边界统一移动所有声部。
    private final AtomicInteger requestedProgress = new AtomicInteger(-1);
    private volatile int progress;

    private final Runnable onPlaybackEnd;

    public WaterfallPlayer(Runnable onPlaybackEnd) {
        super(Minecraft.getInstance().player);
        this.onPlaybackEnd = onPlaybackEnd;
    }

    @Override
    public void endCallback() {
        onPlaybackEnd.run();
    }

    @Override
    public boolean open(File file) {
        requestedProgress.set(-1);
        progress = 0;
        waterNotes.clear();
        currentTick = 0;
        // 启动播放前预先解析所有音轨的瀑布音符。
        try {
            Sequence sequence = MidiSystem.getSequence(file);
            for (Track track : sequence.getTracks()) {
                parseWaterNotes(track);
            }
            waterNotes.sort(Comparator.comparingLong(WaterfallNote::startTick));
        } catch (Exception e) {
            e.printStackTrace();
        }
        return super.open(file);
    }

    public int getProgress() {
        int pending = requestedProgress.get();
        return pending >= 0 ? pending : progress;
    }

    public void seek(int percent) {
        requestedProgress.set(Math.max(0, Math.min(100, percent)));
    }

    @Override
    public void handleStep() {
        if (step < allEvents.size()) {
            currentTick = allEvents.get(step).getTick();
        }
        lastStepTime = System.currentTimeMillis();
        currentMsPerTick = msPerTick;
        updateProgressBar();
    }

    private void updateProgressBar() {
        if (allEvents.isEmpty()) return;
        int requested = requestedProgress.getAndSet(-1);
        if (requested >= 0) {
            int seekStep = Math.min(allEvents.size() - 1, (int) (allEvents.size() * (requested / 100.0)));
            if (seekStep >= 0 && seekStep < allEvents.size()) {
                step = seekStep;
                long targetTick = allEvents.get(step).getTick();
                for (var channel : channels) {
                    channel.set(targetTick);
                }
                for (long lookupTick = targetTick; lookupTick >= 0; lookupTick -= 1) {
                    if (msPerTickChanges.get(lookupTick) != null) {
                        msPerTick = msPerTickChanges.get(lookupTick);
                        break;
                    }
                }
                lastTick = targetTick;
                currentTick = targetTick;
            }
        }
        progress = (int) ((step + 1) * 100L / allEvents.size());
    }

    public List<WaterfallNote> getWaterNotes() {
        return waterNotes;
    }

    public long getCurrentTick() {
        return currentTick;
    }

    public long getLastStepTime() {
        return lastStepTime;
    }

    public double getCurrentMsPerTick() {
        return currentMsPerTick;
    }

    private void parseWaterNotes(Track track) {
        // 以（通道 << 8）| 音符为键，记录尚未结束的音符。
        record Pending(int note, int velocity, long startTick, int channel) {}
        var pending = new HashMap<Integer, Pending>();

        for (int i = 0; i < track.size(); i++) {
            MidiEvent event = track.get(i);
            if (!(event.getMessage() instanceof ShortMessage sm)) continue;

            int cmd = sm.getCommand();
            int data1 = sm.getData1();
            int data2 = sm.getData2();

            if (cmd == ShortMessage.NOTE_ON && data2 > 0) {
                int key = (sm.getChannel() << 8) | data1;
                pending.put(key, new Pending(data1, data2, event.getTick(), sm.getChannel()));
            } else if (cmd == ShortMessage.NOTE_OFF || (cmd == ShortMessage.NOTE_ON && data2 == 0)) {
                int key = (sm.getChannel() << 8) | data1;
                Pending p = pending.remove(key);
                if (p != null) {
                    long duration = event.getTick() - p.startTick;
                    if (duration > 0) {
                        waterNotes.add(new WaterfallNote(p.note, p.velocity, p.startTick, duration, p.channel));
                    }
                }
            }
        }
    }

}
