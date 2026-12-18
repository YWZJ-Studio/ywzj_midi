package org.ywzj.midi.gui.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.sighs.apricityui.event.MouseEvent;
import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.init.Element;
import com.sighs.apricityui.screen.ApricityScreen;
import net.minecraft.network.chat.Component;
import org.ywzj.midi.gui.waterfall.WaterfallPlayer;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;

abstract class ConcertScreen extends ApricityScreen {

    private final Component caption;
    private Document boundDocument;
    private int progressTrack;
    private int draggingTrack;
    private int pendingSeek;
    private long progressDuration;
    private long progressTime;

    protected ConcertScreen(String template, Component caption) {
        super("screens/ywzj_midi/" + template + ".html");
        this.caption = caption;
    }

    @Override
    public Component getTitle() {
        return caption;
    }

    @Override
    protected final void init() {
        super.init();
        Document document = getLinkedDocument();
        // 调整窗口大小时 AUI 会复用文档，同一份文档只绑定一次事件。
        if (document != null && document != boundDocument) {
            boundDocument = document;
            el("page-title").setTextContent(caption.getString());
            click("close", this::onClose);
            bind();
        }
    }

    protected abstract void bind();

    @Override
    public void removed() {
        boundDocument = null;
        super.removed();
    }

    protected Element el(String id) {
        return getLinkedDocument().getElementById(id);
    }

    protected static String ui(String key) {
        return Component.translatable("ui.ywzj_midi." + key).getString();
    }

    protected void click(String id, Runnable action) {
        el(id).addEventListener("click", event -> action.run());
    }

    protected Element append(Element parent, String tag, String css, String text) {
        Element child = getLinkedDocument().createElement(tag);
        child.setClassName(css);
        child.setTextContent(text);
        return parent.appendChild(child);
    }

    protected static String filename(Path path) {
        return path.getFileName().toString();
    }

    protected <T> void choices(Element select, List<T> values, Function<T, String> label,
                               T selected, String placeholder, Consumer<T> onChange) {
        select.replaceChildren();
        option(select, "", placeholder);
        for (int i = 0; i < values.size(); i++) {
            option(select, Integer.toString(i), label.apply(values.get(i)));
        }
        select.setSelectedIndex(selected == null ? 0 : values.indexOf(selected) + 1);
        select.addEventListener("change", event -> {
            int index = select.getSelectedIndex() - 1;
            onChange.accept(index >= 0 && index < values.size() ? values.get(index) : null);
        });
    }

    private void option(Element select, String value, String text) {
        Element option = getLinkedDocument().createElement("option");
        option.setAttribute("value", value);
        option.setTextContent(text);
        select.appendChild(option);
    }

    protected static String rangePosition(int value, int min, int max) {
        double percent = max > min ? 100.0 * (value - min) / (max - min) : 50.0;
        return "left:" + percent + "%";
    }

    protected Element range(Element input, int initial, IntConsumer change) {
        Element panel = input.parentElement;
        panel.getClassList().toggle("fixed", input.isDisabled());
        // 面板和推帽只绘制外观，鼠标拖动、焦点与方向键仍由 AUI 的范围输入处理。
        append(panel, "div", "fader-face", "").setAttribute("aria-hidden", "true");
        Element scale = append(panel, "div", "fader-scale", "");
        scale.setAttribute("aria-hidden", "true");
        append(scale, "i", "horizontal-rail", "");
        if (!panel.getClassList().contains("compass-fader")) {
            for (int mark = 0; mark <= 8; mark++) {
                append(scale, "i", mark % 2 == 0 ? "fader-tick major" : "fader-tick", "")
                        .setAttribute("style", rangePosition(mark, 0, 8));
            }
        }
        Element cap = append(scale, "i", "fader-cap", "");
        int min = Integer.parseInt(input.getAttribute("min"));
        int max = Integer.parseInt(input.getAttribute("max"));
        input.setValue(Integer.toString(initial));
        cap.setAttribute("style", rangePosition(initial, min, max));
        // 两端推帽超出轨道半个帽宽，按住外侧也能开始拖动。
        panel.addEventListener("mousedown", event -> {
            if (event.target == panel && event instanceof MouseEvent mouse && mouse.button == 0 && !input.isDisabled()) {
                MouseEvent.dispatchToTarget(mouse.clone(), getLinkedDocument(), input);
            }
        });
        input.addEventListener("input", event -> {
            int value = (int) input.getValueAsNumber();
            cap.setAttribute("style", rangePosition(value, min, max));
            change.accept(value);
        });
        return scale;
    }

    protected void bindProgress(WaterfallPlayer player) {
        bindProgress();
        syncProgress(player);
    }

    protected void bindProgress() {
        Element input = el("progress");
        progressTime = -1;
        progressDuration = -1;
        draggingTrack = 0;
        pendingSeek = -1;
        input.addEventListener("mousedown", event -> draggingTrack = progressTrack);
        range(input, 0, value -> {
            if (!input.isDisabled()) {
                pendingSeek = value;
                showPosition(progressDuration * value / 10000, value);
            }
        });
    }

    protected void syncProgress(WaterfallPlayer player) {
        syncProgress(1, player.getPosition(), player.getDurationMillis(), player::requestSeek);
    }

    protected void syncProgress(int track, long elapsed, long duration, IntConsumer seek) {
        Element input = el("progress");
        boolean dragging = getLinkedDocument().getPressedElement() == input;
        boolean enabled = duration > 0 && elapsed >= 0;
        boolean changed = progressTrack != track || progressDuration != duration || (progressTime < 0) != (elapsed < 0);
        if (changed) {
            input.setDisabled(!enabled);
            input.parentElement.getClassList().toggle("fixed", !enabled);
            progressTrack = track;
            progressDuration = duration;
        }
        // 拖动中换曲时丢弃旧手势，松手后只向原曲提交一次跳转。
        if (!enabled || (draggingTrack != 0 && draggingTrack != track)) {
            pendingSeek = -1;
            changed = true;
        }
        if (!dragging) {
            draggingTrack = 0;
            if (pendingSeek >= 0) {
                seek.accept(pendingSeek);
                pendingSeek = -1;
                return;
            }
        }
        if (pendingSeek >= 0 || (!changed && progressTime == elapsed)) {
            return;
        }
        progressTime = elapsed;
        int value = enabled ? (int) (elapsed * 10000 / duration) : 0;
        if (value != (int) input.getValueAsNumber()) {
            input.setValue(Integer.toString(value));
            input.parentElement.querySelector(".fader-cap").setAttribute("style", rangePosition(value, 0, 10000));
        }
        showPosition(Math.max(0, elapsed), value);
    }

    private void showPosition(long millis, int value) {
        String text = time(millis) + " / " + time(progressDuration) + "    " + value / 100 + "%";
        Element readout = el("progress-value");
        if (!text.equals(readout.getTextContent())) {
            readout.setTextContent(text);
        }
    }

    private static String time(long millis) {
        long seconds = millis / 1000;
        return String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
    }

    protected void show(String id, boolean visible) {
        el(id).getClassList().toggle("hidden", !visible);
    }

    protected boolean editingField() {
        Element active = getLinkedDocument() == null ? null : getLinkedDocument().getActiveElement();
        return active != null && ("SELECT".equalsIgnoreCase(active.tagName)
                || ("INPUT".equalsIgnoreCase(active.tagName) && !"range".equals(active.getType())));
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (super.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }
        if (!editingField() && minecraft.options.keyInventory.isActiveAndMatches(InputConstants.getKey(keyCode, scanCode))) {
            onClose();
            return true;
        }
        return false;
    }

}
