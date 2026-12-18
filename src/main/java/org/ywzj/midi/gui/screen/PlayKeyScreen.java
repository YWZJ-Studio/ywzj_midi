package org.ywzj.midi.gui.screen;

import com.sighs.apricityui.init.Element;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.ywzj.midi.all.AllSounds;
import org.ywzj.midi.instrument.Instrument;
import org.ywzj.midi.util.MidiUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public abstract class PlayKeyScreen extends MidiInstrumentScreen {

    private static final String SHORTCUTS = "1234567890-=QWERTYUIOP[]";
    private final List<Element> buttons = new ArrayList<>();
    private final int lowestNote;
    private final int lastStart;
    private final int keyCount;
    private int firstNote;
    protected int velocity = 64;

    protected PlayKeyScreen(Instrument instrument, Vec3 pos, Component title) {
        super(instrument, pos, title);
        lowestNote = MidiUtils.notationToNote(instrument.getKeyStart());
        int highestNote = MidiUtils.notationToNote(instrument.getKeyEnd());
        keyCount = Math.min(SHORTCUTS.length(), Math.max(0, highestNote - lowestNote + 1));
        lastStart = highestNote - keyCount + 1;
        // 优先从中央 C 起排，高低两端都限制在乐器音域内。
        firstNote = Math.max(lowestNote, Math.min(MidiUtils.notationToNote("c4"), lastStart));
    }

    @Override
    protected void bind() {
        super.bind();
        buttons.clear();
        show("performance", true);
        show("dynamics", true);
        range(el("velocity"), velocity, value -> {
            velocity = value;
            el("velocity-value").setTextContent(Integer.toString(value));
        });
        el("velocity-value").setTextContent(Integer.toString(velocity));
        Element slider = el("keyboard-start");
        slider.setAttribute("min", Integer.toString(lowestNote));
        slider.setAttribute("max", Integer.toString(lastStart));
        slider.setDisabled(keyCount == 0 || lowestNote >= lastStart);
        Element scale = range(slider, firstNote, this::moveKeyboard);

        // 短刻线间隔三个半音，整八度标出 C 音，刻度与推帽共用同一段行程。
        for (int note = lowestNote; note <= lastStart; note++) {
            if (note % 3 != 0) {
                continue;
            }
            boolean octave = note % 12 == 0;
            String position = rangePosition(note, lowestNote, lastStart);
            append(scale, "i", octave ? "fader-tick major" : "fader-tick", "").setAttribute("style", position);
            if (octave) {
                append(scale, "span", "compass-note", pitchLabel(note)).setAttribute("style", position);
            }
        }

        for (int i = 0; i < keyCount; i++) {
            int index = i;
            Element key = append(el("keyboard"), "button", "key", "");
            append(key, "span", "pitch", "");
            append(key, "span", "shortcut", String.valueOf(SHORTCUTS.charAt(i)));
            key.addEventListener("click", event -> strike(index));
            buttons.add(key);
        }
        refreshKeyboard();
    }

    private void moveKeyboard(int value) {
        int start = Math.max(lowestNote, Math.min(value, lastStart));
        if (start == firstNote) {
            return;
        }
        // 停止滑出键盘的持续音，留在窗口内的音符仍可用新位置的琴键关闭。
        for (int i = 0; i < keyCount; i++) {
            int note = firstNote + i;
            if (note < start || note >= start + keyCount) {
                String notation = MidiUtils.noteToNotation(note);
                if (isSounding(notation)) {
                    playKey(notation);
                }
            }
        }
        firstNote = start;
        refreshKeyboard();
    }

    private void refreshKeyboard() {
        if (keyCount == 0) {
            return;
        }
        var sounds = AllSounds.INSTRUMENT_WITH_SOUNDS.get(instrument.getInstrumentId());
        int lastNote = firstNote + keyCount - 1;
        // 按白键宽度定位，黑键跨在相邻白键的接缝上。拖动时复用同一排琴键。
        int whiteCount = 0;
        for (int note = firstNote; note <= lastNote; note++) {
            if (!MidiUtils.noteToNotation(note).contains("s")) {
                whiteCount++;
            }
        }
        boolean startsSharp = MidiUtils.noteToNotation(firstNote).contains("s");
        boolean endsSharp = MidiUtils.noteToNotation(lastNote).contains("s");
        double slots = whiteCount + (startsSharp ? 0.5 : 0) + (endsSharp ? 0.5 : 0);
        double cursor = startsSharp ? 0.5 : 0;
        for (int note = firstNote; note <= lastNote; note++) {
            String notation = MidiUtils.noteToNotation(note);
            boolean sharp = notation.contains("s");
            double left = sharp ? cursor - 0.31 : cursor++;
            Element key = buttons.get(note - firstNote);
            key.setClassName(sharp ? "key sharp" : "key");
            key.setAttribute("style", String.format(Locale.ROOT, "left:%.5f%%;width:%.5f%%",
                    100 * left / slots, 100 * (sharp ? 0.62 : 1) / slots));
            String pitch = pitchLabel(note);
            key.setAttribute("aria-label", pitch);
            key.getChildren().get(0).setTextContent(pitch);
            key.setDisabled(sounds == null || !sounds.containsKey(instrument.getName() + "_" + notation));
            key.getClassList().toggle("sounding", isSounding(notation));
        }
        String compass = pitchLabel(firstNote) + " – " + pitchLabel(lastNote);
        el("compass").setTextContent(compass);
        el("keyboard-start").setAttribute("aria-valuetext", compass);
    }

    private void strike(int index) {
        Element key = buttons.get(index);
        if (key.isDisabled()) {
            return;
        }
        String notation = MidiUtils.noteToNotation(firstNote + index);
        playKey(notation);
        key.getClassList().toggle("sounding", isSounding(notation));
    }

    protected void releaseAfter(int milliseconds, Runnable release) {
        var level = minecraft.level;
        // 停音回到客户端线程；离开演奏时所在的世界后，不再向旧连接发送音符。
        CompletableFuture.delayedExecutor(milliseconds, TimeUnit.MILLISECONDS, minecraft::execute).execute(() -> {
            if (minecraft.level == level && minecraft.getConnection() != null) {
                release.run();
            }
        });
    }

    protected abstract void playKey(String notation);

    protected boolean isSounding(String notation) {
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        int index = MidiUtils.keyCodeToIndex(keyCode);
        if (modifiers == 0 && !editingField() && index >= 0 && index < buttons.size() && !buttons.get(index).isDisabled()) {
            strike(index);
            buttons.get(index).getClassList().add("pressed");
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        int index = MidiUtils.keyCodeToIndex(keyCode);
        if (index >= 0 && index < buttons.size()) {
            buttons.get(index).getClassList().remove("pressed");
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

}
