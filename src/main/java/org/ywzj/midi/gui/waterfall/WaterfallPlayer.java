package org.ywzj.midi.gui.waterfall;

import net.minecraft.client.Minecraft;
import org.ywzj.midi.instrument.player.MidiPlayer;

import javax.sound.midi.*;
import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;

public class WaterfallPlayer extends MidiPlayer {

    private final List<WaterfallNote> waterNotes = new ArrayList<>();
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
        waterNotes.clear();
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
        return durationMillis > 0 ? (int) (getPosition() * 100 / durationMillis) : 0;
    }

    public void seek(int percent) {
        requestSeek(Math.max(0, Math.min(100, percent)) * 100);
    }

    public List<WaterfallNote> getWaterNotes() {
        return waterNotes;
    }

    public long getCurrentTick() {
        return tickAtTime(getPosition());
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
