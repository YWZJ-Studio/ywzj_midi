package org.ywzj.midi.gui.screen;

import com.sighs.apricityui.init.Element;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.ywzj.midi.audio.ClientPlayerInstance;
import org.ywzj.midi.audio.stream.Mp3Stream;
import org.ywzj.midi.storage.MidiFiles;

import java.nio.file.Path;
import java.util.List;

public class MusicPlayerScreen extends ConcertScreen {

    private final ClientPlayerInstance player;
    private final Vec3 pos;
    private List<Path> files = List.of();
    private Path selected;
    private boolean busy;
    private boolean playing;
    private Mp3Stream currentStream;
    private int trackId;

    public MusicPlayerScreen(Vec3 pos, Component title, ClientPlayerInstance player) {
        super("player", title);
        this.pos = pos;
        this.player = player;
        player.setScreen(this);
    }

    @Override
    protected void bind() {
        files = MidiFiles.getMusics();
        if (!files.contains(selected)) {
            selected = null;
        }
        if (!busy) {
            playing = player.isPlaying();
        }
        el("library-count").setTextContent(Integer.toString(files.size()));
        for (int i = 0; i < files.size(); i++) {
            Path path = files.get(i);
            Element row = append(el("library"), "button", "track", "");
            append(row, "span", "track-index", Integer.toString(i + 1));
            append(row, "span", "track-name", filename(path));
            row.addEventListener("click", event -> select(path));
            row.addEventListener("dblclick", event -> {
                select(path);
                play(Source.LOCAL);
            });
        }
        show("empty-library", files.isEmpty());
        click("local", () -> play(Source.LOCAL));
        click("round", () -> play(Source.PLAYLIST));
        click("network", () -> play(Source.NETWORK));
        bindProgress();
        select(selected);
        updateProgress();
    }

    @Override
    public void removed() {
        currentStream = null;
        super.removed();
    }

    @Override
    public void tick() {
        if (getLinkedDocument() != null) {
            updateProgress();
        }
    }

    private void updateProgress() {
        Mp3Stream stream = busy ? null : player.getPlaybackStream();
        if (stream != currentStream) {
            currentStream = stream;
            trackId++;
            if (stream != null) {
                playing = true;
            }
            refresh();
        }
        if (stream == null) {
            syncProgress(0, -1, 0, value -> {});
        } else {
            syncProgress(trackId, stream.getPositionMillis(), stream.getDurationMillis(), stream::requestSeek);
        }
    }

    private void select(Path path) {
        selected = path;
        if (getLinkedDocument() == null) {
            return;
        }
        List<Element> rows = el("library").getChildren();
        for (int i = 0; i < rows.size(); i++) rows.get(i).getClassList().toggle("selected", files.get(i).equals(path));
        refresh();
    }

    private void refresh() {
        if (getLinkedDocument() == null) {
            return;
        }
        el("local").setTextContent(ui(playing ? "server_stop" : "play_local_music"));
        el("round").setTextContent(ui(playing ? "server_stop" : "play_round"));
        el("network").setTextContent(ui(playing ? "server_stop" : "play_net_music"));
        el("local").setDisabled(busy || (!playing && selected == null));
        el("round").setDisabled(busy || (!playing && files.isEmpty()));
        el("network").setDisabled(busy);
        String name = player.musicName == null ? "" : player.musicName;
        String host = player.playerName == null ? "" : player.playerName;
        String title = playing ? (host.isBlank() ? name : host + ui("is_now_playing") + name) : "";
        el("now-playing").setTextContent(title);
        el("now-playing").setAttribute("title", title);
    }

    private void play(Source source) {
        if (busy) {
            return;
        }
        Path path = selected;
        List<Path> playlist = List.copyOf(files);
        String url = el("url").getValue();
        String name = el("name").getValue();
        String title = name.isBlank() ? ui("net_music") : name;
        busy = true;
        refresh();
        el("status").setTextContent("");
        new Thread(() -> {
            boolean started = false;
            String error = "";
            try {
                if (player.isPlaying()) {
                    player.stopSyncRound();
                } else {
                    started = switch (source) {
                        case NETWORK -> player.playNet(pos, url, title);
                        case LOCAL -> path != null && player.playSync(pos, path.toUri().toASCIIString(), filename(path));
                        case PLAYLIST -> {
                            player.playSyncRound(pos, playlist, path);
                            yield player.isPlaying();
                        }
                    };
                    if (!started) {
                        error = source == Source.NETWORK ? "wrong_url" : "play_failed";
                    }
                }
            } finally {
                boolean result = started;
                String message = error;
                Minecraft.getInstance().execute(() -> {
                    busy = false;
                    playing = result;
                    refresh();
                    if (getLinkedDocument() != null && !message.isEmpty()) {
                        el("status").setTextContent(ui(message));
                    }
                });
            }
        }, "Concert music playback").start();
    }

    public void callbackPlayEnd() {
        Minecraft.getInstance().execute(() -> {
            playing = player.isPlaying();
            refresh();
        });
    }

    public void callbackPlayNext(Path nextPath) {
        Minecraft.getInstance().execute(() -> select(nextPath));
    }

    private enum Source { LOCAL, PLAYLIST, NETWORK }

}
