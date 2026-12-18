package org.ywzj.midi.gui.screen;

import com.google.gson.Gson;
import com.sighs.apricityui.init.Element;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.ywzj.midi.YwzjMidi;
import org.ywzj.midi.entity.FakePlayerEntity;
import org.ywzj.midi.network.Channel;
import org.ywzj.midi.network.message.CPlayMidi;
import org.ywzj.midi.storage.ConductorConfig;
import org.ywzj.midi.storage.MidiFiles;
import org.ywzj.midi.util.FileTransfer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class ServerMidiScreen extends ConcertScreen {

    private FakePlayerEntity conductor;
    private CompoundTag playback;
    private CPlayMidi sentSeek;
    private boolean ready;
    private final List<Entry> entries = new ArrayList<>();
    private List<Path> mids;
    private List<Path> configs;
    private boolean uploading;

    private static class Entry {

        Path midi;
        Path config;

    }

    public ServerMidiScreen(Component title, FakePlayerEntity conductor) {
        super("server", title);
        this.conductor = conductor;
        entries.add(new Entry());
    }

    public void setConductor(FakePlayerEntity conductor) {
        this.conductor = conductor;
    }

    @Override
    protected void bind() {
        mids = MidiFiles.getMids();
        configs = ConductorConfig.getConfigs();
        click("add", () -> {
            if (entries.size() < 42) {
                entries.add(new Entry());
                renderEntries();
            }
        });
        click("play", this::play);
        click("stop", () -> command(CPlayMidi.STOP));
        click("loop", () -> command(CPlayMidi.LOOP));
        renderEntries();
        playback = null;
        bindProgress();
        updatePlayback();
    }

    private void renderEntries() {
        Element list = el("playlist");
        list.replaceChildren();
        for (Entry entry : entries) {
            if (!mids.contains(entry.midi)) {
                entry.midi = null;
            }
            if (!configs.contains(entry.config)) {
                entry.config = null;
            }
            Element row = append(list, "div", "playlist-row", "");
            append(row, "span", "track-index", Integer.toString(entries.indexOf(entry) + 1));
            choices(append(row, "select", "file", ""), mids, ConcertScreen::filename, entry.midi, ui("select_mid"), path -> entry.midi = path);
            choices(append(row, "select", "file", ""), configs, ConcertScreen::filename, entry.config, ui("select_config"), path -> entry.config = path);
            Element remove = append(row, "button", "remove", "−");
            remove.setAttribute("aria-label", ui("remove"));
            remove.setDisabled(entries.size() == 1);
            remove.addEventListener("click", event -> {
                entries.remove(entry);
                renderEntries();
            });
        }
        el("add").setDisabled(entries.size() >= 42);
        el("play").setDisabled(uploading);
    }

    private void command(short op) {
        Channel.CHANNEL.sendToServer(new CPlayMidi("", "", conductor.getId(), op));
    }

    private void play() {
        if (uploading) {
            return;
        }
        if (entries.stream().anyMatch(entry -> entry.midi == null || entry.config == null)) {
            el("status").setTextContent(Component.translatable("info.ywzj_midi.mid_config_not_match").getString());
            return;
        }
        // 按提交时的曲单顺序取快照，上传期间的编辑只影响下一次播放。
        List<Path> files = entries.stream().map(e -> e.midi).toList();
        List<Path> settings = entries.stream().map(e -> e.config).toList();
        int conductorId = conductor.getId();
        uploading = true;
        el("play").setDisabled(true);
        el("status").setTextContent(ui("uploading"));
        new Thread(() -> {
            String result = "";
            try {
                List<String> contents = new ArrayList<>();
                for (Path file : settings) contents.add(Files.readString(file));
                for (Path file : files) FileTransfer.upload(file.toFile(), (short) 0);
                Gson gson = new Gson();
                Channel.CHANNEL.sendToServer(new CPlayMidi(gson.toJson(files.stream().map(ConcertScreen::filename).toList()),
                        gson.toJson(contents), conductorId, CPlayMidi.PLAY));
            } catch (Exception e) {
                YwzjMidi.LOGGER.warn("Could not send the concert playlist", e);
                result = "upload_failed";
            }
            String status = result;
            Minecraft.getInstance().execute(() -> {
                uploading = false;
                if (getLinkedDocument() != null) {
                    el("play").setDisabled(false);
                    el("status").setTextContent(status.isEmpty() ? "" : ui(status));
                }
            });
        }, "Concert playlist upload").start();
    }

    @Override
    public void tick() {
        if (conductor.isRemoved() || conductor.level() != minecraft.level) {
            onClose();
        } else if (getLinkedDocument() != null) {
            updatePlayback();
        }
    }

    private void updatePlayback() {
        var data = conductor.getEntityData();
        var current = data.get(FakePlayerEntity.PLAYBACK);
        long elapsed = data.get(FakePlayerEntity.POSITION);
        if (current != playback || ready != (elapsed >= 0)) {
            playback = current;
            ready = elapsed >= 0;
            boolean active = !current.isEmpty();
            String title = ui("server_idle");
            if (active) {
                title = current.getInt("Index") + " / " + current.getInt("Count") + "  " + current.getString("Name");
                if (!ready) {
                    title = ui("server_ready") + "  " + title;
                }
            }
            el("current-piece").setTextContent(title);
            el("current-piece").setAttribute("title", title);
            el("stop").setDisabled(!active);
            el("loop").setDisabled(!active);
            el("loop").setAttribute("aria-pressed", Boolean.toString(current.getBoolean("Loop")));
        }
        int trackId = current.getInt("TrackId");
        long duration = current.getLong("Duration");
        // 松手后屏蔽仍在路上的旧进度。换曲、收到本次确认或请求超时后恢复同步。
        if (sentSeek != null) {
            if (!ready || trackId != sentSeek.trackId || current.getLong("SeekId") == sentSeek.seekId
                    || System.nanoTime() - sentSeek.seekId > 3_000_000_000L) {
                sentSeek = null;
            } else {
                elapsed = duration * sentSeek.position / 10000;
            }
        }
        syncProgress(trackId, elapsed, duration, value -> {
            sentSeek = CPlayMidi.seek(conductor.getId(), trackId, value);
            Channel.CHANNEL.sendToServer(sentSeek);
        });
    }

}
