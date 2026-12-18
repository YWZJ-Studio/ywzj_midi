package org.ywzj.midi.gui.screen;

import com.sighs.apricityui.event.KeyEvent;
import com.sighs.apricityui.event.MouseEvent;
import com.sighs.apricityui.init.Element;
import com.sighs.apricityui.render.GeometryQueryScope;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import org.ywzj.midi.all.AllInstruments;
import org.ywzj.midi.entity.FakePlayerEntity;
import org.ywzj.midi.gui.ScreenManager;
import org.ywzj.midi.instrument.Instrument;
import org.ywzj.midi.instrument.player.ConductorMidiPlayer;
import org.ywzj.midi.instrument.player.MidiPlayer;
import org.ywzj.midi.storage.ConductorConfig;
import org.ywzj.midi.storage.MidiFiles;

import java.nio.file.Path;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

public class ConductorScreen extends ConcertScreen {

    private final List<Part> parts = new ArrayList<>();
    private List<Instrument> instruments;
    private List<LivingEntity> players;
    private Path selectedMidi;
    private Path openedMidi;
    private int selectedPart;
    private ConductorMidiPlayer player;
    public volatile boolean needConductor = true;

    private static class Part {

        final MidiPlayer.Channel channel;
        final Set<UUID> players = new LinkedHashSet<>();
        Instrument instrument;
        int volume = 127;

        Part(MidiPlayer.Channel channel) {
            this.channel = channel;
        }

    }

    public ConductorScreen(Component title) {
        super("conductor", title);
    }

    @Override
    protected void bind() {
        if (player == null) {
            player = new ConductorMidiPlayer(this);
        }
        Player self = minecraft.player;
        players = new ArrayList<>(self.level().getEntitiesOfClass(LivingEntity.class, self.getBoundingBox().inflate(32),
                entity -> entity != self && (entity instanceof Player || entity instanceof FakePlayerEntity || entity instanceof TamableAnimal)));
        players.add(self);
        instruments = AllInstruments.getInstruments().stream().filter(i -> !"aa775".equals(i.getName())).toList();
        List<Path> mids = MidiFiles.getMids();
        if (!mids.contains(selectedMidi)) {
            selectedMidi = null;
        }
        choices(el("midi"), mids, ConcertScreen::filename, selectedMidi, ui("select_mid"), path -> {
            selectedMidi = path;
            updateTransport();
        });
        show("no-midi", mids.isEmpty());
        Element search = el("receiver-search");
        search.setAttribute("placeholder", ui("search_players"));
        search.addEventListener("input", event -> filterReceivers());
        choices(el("instrument"), instruments, i -> i.getData().getName().getString(), null, "—", instrument -> {
            if (!parts.isEmpty()) {
                current().instrument = instrument;
            }
        });
        click("conduct", () -> {
            needConductor = !needConductor;
            updateTransport();
        });
        click("open", this::openMidi);
        click("play", this::togglePlay);
        click("waterfall", () -> ScreenManager.openWaterfallScreen(player, this));
        bindProgress(player);
        renderTracks();
        updateTransport();
    }

    private Part current() {
        return parts.get(selectedPart);
    }

    private void openMidi() {
        if (selectedMidi == null || player.isPlaybackActive()) {
            return;
        }
        parts.clear();
        openedMidi = null;
        selectedPart = 0;
        if (player.open(selectedMidi.toFile())) {
            openedMidi = selectedMidi;
            ConductorConfig.MidConfig config = ConductorConfig.get(filename(selectedMidi));
            for (MidiPlayer.Channel channel : player.getChannels()) {
                Part part = new Part(channel);
                if (config != null && config.getChannelUnits() != null && parts.size() < config.getChannelUnits().size()) {
                    var unit = config.getChannelUnits().get(parts.size());
                    if (unit != null) {
                        var id = unit.getInstrumentIdAsResourceLocation();
                        part.instrument = id == null ? null : AllInstruments.fromId(id);
                        part.volume = Math.max(0, Math.min(127, unit.getVol()));
                        channel.setIgnoredByConductor(unit.isIgnoredByConductor());
                        channel.setMuted(unit.isMuted());
                        players.stream().filter(p -> unit.getPlayerNames().contains(p.getName().getString()))
                                .map(LivingEntity::getUUID).forEach(part.players::add);
                    }
                }
                if (part.players.isEmpty()) {
                    part.players.add(minecraft.player.getUUID());
                }
                parts.add(part);
            }
        }
        renderTracks();
        updateTransport();
    }

    private void renderTracks() {
        Element list = el("tracks");
        list.replaceChildren();
        for (int i = 0; i < parts.size(); i++) {
            int index = i;
            Part part = parts.get(i);
            Element strip = append(list, "div", "channel", "");
            append(strip, "span", "channel-number", Integer.toString(i + 1));
            Element readout = append(strip, "span", "level", Integer.toString(part.volume));
            bindFader(strip, readout, part, index);
            Element switches = append(strip, "div", "channel-switches", "");
            bindSwitch(switches, index, "baton", "ignore_part", "include_part",
                    part.channel::isIgnoredByConductor, part.channel::setIgnoredByConductor);
            bindSwitch(switches, index, "microphone", "mute_part", "unmute_part",
                    part.channel::isMuted, part.channel::setMuted);
            Element name = append(strip, "button", "channel-name", part.channel.instrumentName);
            name.setAttribute("title", part.channel.instrumentName);
            name.addEventListener("click", event -> selectPart(index));
        }
        el("part-count").setTextContent(Integer.toString(parts.size()));
        show("tracks", !parts.isEmpty());
        show("empty-tracks", parts.isEmpty());
        show("editor", !parts.isEmpty());
        if (!parts.isEmpty()) {
            renderPart();
        }
    }

    private void selectPart(int index) {
        if (selectedPart == index) {
            return;
        }
        selectedPart = index;
        renderPart();
    }

    private void bindSwitch(Element row, int index, String icon, String action, String undo,
                            BooleanSupplier isPressed, Consumer<Boolean> setPressed) {
        Element button = append(row, "button", "channel-switch " + icon, "");
        String partName = parts.get(index).channel.instrumentName + " · ";
        button.setAttribute("aria-label", partName + ui(action));
        Element image = append(button, "texture", "switch-icon", "");
        image.setAttribute("src", "ywzj_midi:textures/ui/" + icon + ".png");
        image.setAttribute("blur", "true");
        image.setAttribute("aria-hidden", "true");
        Element cross = append(button, "texture", "switch-cross", "");
        cross.setAttribute("src", "ywzj_midi:textures/ui/switch_cross.png");
        cross.setAttribute("blur", "true");
        cross.setAttribute("aria-hidden", "true");
        Runnable refresh = () -> {
            boolean pressed = isPressed.getAsBoolean();
            button.setAttribute("aria-pressed", Boolean.toString(pressed));
            button.setAttribute("title", partName + ui(pressed ? undo : action));
            cross.getClassList().toggle("hidden", !pressed);
        };
        refresh.run();
        button.addEventListener("click", event -> {
            selectPart(index);
            setPressed.accept(!isPressed.getAsBoolean());
            refresh.run();
            saveConfig();
        });
    }

    private void bindFader(Element strip, Element readout, Part part, int index) {
        Element fader = append(strip, "div", "fader", "");
        fader.setAttribute("role", "slider");
        fader.setAttribute("tabindex", "0");
        fader.setAttribute("aria-label", part.channel.instrumentName + " · " + ui("volume"));
        fader.setAttribute("aria-orientation", "vertical");
        fader.setAttribute("aria-valuemin", "0");
        fader.setAttribute("aria-valuemax", "127");
        append(fader, "div", "fader-rail", "");
        // 长刻线标记实际 MIDI 音量，每四档补一条短刻线。
        for (int mark = 0; mark <= 128; mark += 4) {
            int value = Math.min(mark, 127);
            boolean major = mark % 16 == 0;
            String top = volumePosition(value);
            append(fader, "i", major ? "graduation major" : "graduation", "").setAttribute("style", top);
            if (major) {
                append(fader, "span", "scale-label", Integer.toString(value)).setAttribute("style", top);
            }
        }
        Element cap = append(fader, "div", "fader-cap", "");
        IntConsumer setVolume = value -> {
            part.volume = Math.max(0, Math.min(127, value));
            part.channel.volume(part.volume / 127f);
            String level = Integer.toString(part.volume);
            readout.setTextContent(level);
            fader.setAttribute("aria-valuenow", level);
            cap.setAttribute("style", volumePosition(part.volume));
        };
        setVolume.accept(part.volume);
        // 使用文档坐标计算推子位置，拖出通道后仍由按下时的推子接收移动事件。
        Consumer<MouseEvent> drag = mouse -> {
            var bounds = fader.getBoundingClientRect();
            if (bounds.height > 0) {
                setVolume.accept((int) Math.round(127 * (1 - (mouse.clientY - bounds.y) / bounds.height)));
            }
        };
        fader.addEventListener("mousedown", event -> {
            if (event instanceof MouseEvent mouse && mouse.button == 0) {
                selectPart(index);
                drag.accept(mouse);
            }
        });
        fader.addEventListener("mousemove", event -> {
            if (event instanceof MouseEvent mouse && getLinkedDocument().getPressedElement() == fader) {
                drag.accept(mouse);
            }
        });
        fader.addEventListener("keydown", event -> {
            if (!(event instanceof KeyEvent key)) {
                return;
            }
            int value = switch (key.key) {
                case "ArrowUp", "ArrowRight" -> part.volume + 1;
                case "ArrowDown", "ArrowLeft" -> part.volume - 1;
                case "Home" -> 0;
                case "End" -> 127;
                default -> -1;
            };
            if (value >= 0) {
                selectPart(index);
                setVolume.accept(value);
                key.preventDefault();
            }
        });
    }

    private static String volumePosition(int value) {
        return "top:" + (100.0 * (127 - value) / 127) + "%";
    }

    private void renderPart() {
        Part part = current();
        var rows = el("tracks").getChildren();
        for (int i = 0; i < rows.size(); i++) rows.get(i).getClassList().toggle("selected", i == selectedPart);
        el("part-name").setTextContent(part.channel.instrumentName);
        el("instrument").setSelectedIndex(part.instrument == null ? 0 : instruments.indexOf(part.instrument) + 1);
        Element receivers = el("receivers");
        receivers.replaceChildren();
        for (LivingEntity entity : players) {
            String name = entity.getName().getString();
            UUID id = entity.getUUID();
            Element button = append(receivers, "button", "chip", name);
            button.setAttribute("title", name);
            button.getClassList().toggle("selected", part.players.contains(id));
            button.setAttribute("aria-pressed", Boolean.toString(part.players.contains(id)));
            button.addEventListener("click", event -> {
                if (!part.players.remove(id)) {
                    part.players.add(id);
                }
                button.getClassList().toggle("selected", part.players.contains(id));
                button.setAttribute("aria-pressed", Boolean.toString(part.players.contains(id)));
            });
        }
        filterReceivers();
    }

    private void filterReceivers() {
        Element list = el("receiver-list");
        if (list.getTargetScrollTop() != 0) {
            try (var scope = GeometryQueryScope.open()) {
                list.setScrollTop(0);
            }
        }
        String query = el("receiver-search").getValue().strip().toLowerCase(Locale.ROOT);
        boolean anyMatch = false;
        // 搜索复用名单按钮，被筛掉的玩家仍保留在当前声部的分配中。
        for (Element button : el("receivers").getChildren()) {
            boolean matches = button.getTextContent().toLowerCase(Locale.ROOT).contains(query);
            button.getClassList().toggle("hidden", !matches);
            anyMatch |= matches;
        }
        show("no-receivers", !anyMatch);
    }

    private void saveConfig() {
        List<ConductorConfig.ChannelUnit> units = new ArrayList<>();
        for (Part part : parts) {
            var names = players.stream().filter(p -> part.players.contains(p.getUUID()))
                    .map(p -> p.getName().getString()).toList();
            units.add(new ConductorConfig.ChannelUnit(part.instrument == null ? null : part.instrument.getInstrumentId().toString(),
                    part.volume, names, part.channel.isIgnoredByConductor(), part.channel.isMuted()));
        }
        var config = new ConductorConfig.MidConfig();
        config.setChannelUnits(units);
        ConductorConfig.save(filename(openedMidi), config);
    }

    private void togglePlay() {
        if (player.isPlaying()) {
            player.stopPlay();
        } else if (!player.isPlaybackActive() && openedMidi != null && openedMidi.equals(selectedMidi)) {
            for (Part part : parts) {
                part.channel.use(part.instrument);
                part.channel.volume(part.volume / 127f);
                part.channel.clearReceiver();
                players.stream().filter(p -> part.players.contains(p.getUUID())).forEach(part.channel::registerReceiver);
            }
            saveConfig();
            player.play(5);
        }
        updateTransport();
    }

    private void updateTransport() {
        el("open").setDisabled(selectedMidi == null || player.isPlaying());
        el("play").setDisabled(!player.isPlaying() && (player.isPlaybackActive() || openedMidi == null || !openedMidi.equals(selectedMidi)));
        el("play").setTextContent(ui(player.isPlaying() ? "server_stop" : "to_play"));
        el("conduct").setTextContent(ui(needConductor ? "conductor_on" : "conductor_off"));
    }

    public void refreshPlayback() {
        Minecraft.getInstance().execute(() -> {
            if (getLinkedDocument() != null) {
                updateTransport();
            }
        });
    }

    @Override
    public void tick() {
        if (getLinkedDocument() != null) {
            syncProgress(player);
        }
    }

}
