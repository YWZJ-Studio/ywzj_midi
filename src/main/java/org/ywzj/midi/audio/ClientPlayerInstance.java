package org.ywzj.midi.audio;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.ywzj.midi.all.AllItems;
import org.ywzj.midi.audio.sound.ClientNetMusicSound;
import org.ywzj.midi.audio.sound.ClientSyncMusicSound;
import org.ywzj.midi.audio.sound.MusicSound;
import org.ywzj.midi.audio.stream.Mp3Stream;
import org.ywzj.midi.gui.screen.MusicPlayerScreen;
import org.ywzj.midi.item.MusicPlayerItem;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@OnlyIn(Dist.CLIENT)
public class ClientPlayerInstance {

    public boolean portable;
    public UUID deviceUuid;
    public volatile UUID soundUuid;
    public String musicName;
    public String playerName;
    private MusicPlayerScreen musicPlayerScreen;
    private PlayList playList;
    private volatile boolean isRound;

    public ClientPlayerInstance() {
        this.portable = false;
        this.deviceUuid = null;
    }

    public ClientPlayerInstance(UUID deviceUuid) {
        this.portable = true;
        this.deviceUuid = deviceUuid;
    }

    public void setScreen(MusicPlayerScreen musicPlayerScreen) {
        this.musicPlayerScreen = musicPlayerScreen;
    }

    public MusicSound getSound() {
        return MusicPlayer.getInstance(soundUuid);
    }

    public Mp3Stream getPlaybackStream() {
        MusicSound sound = getSound();
        if (sound == null || sound.isStopped()) {
            return null;
        }
        if (sound instanceof ClientSyncMusicSound local) {
            return local.stream;
        }
        if (sound instanceof ClientNetMusicSound net && net.isHost) {
            return net.stream;
        }
        return null;
    }

    public boolean isDeviceCarried() {
        var player = Minecraft.getInstance().player;
        if (!portable || player == null) {
            return false;
        }
        ItemStack carried = player.inventoryMenu.getCarried();
        return carried.is(AllItems.MUSIC_PLAYER.get()) && deviceUuid.equals(MusicPlayerItem.getUUID(carried));
    }

    public boolean playNet(Vec3 pos, String url, String musicName) {
        try {
            soundUuid = UUID.randomUUID();
            this.musicName = musicName;
            return MusicPlayer.playClientNetStream(this, pos, url, musicName, 0, true, false);
        } catch (Exception exception) {
            exception.printStackTrace();
            return false;
        }
    }

    public boolean playSync(Vec3 pos, String url, String musicName) {
        try {
            soundUuid = UUID.randomUUID();
            this.musicName = musicName;
            return MusicPlayer.playClientSyncStream(this, pos, url, musicName);
        } catch (Exception exception) {
            exception.printStackTrace();
            return false;
        }
    }

    public void playSyncRound(Vec3 pos, List<Path> musicList, Path selectMusic) {
        playList = new PlayList(pos, musicList, selectMusic);
        isRound = playTrack(playList.get());
    }

    private boolean playTrack(Music track) {
        boolean started = playSync(playList.pos, track.musicPath.toUri().toASCIIString(), track.musicName);
        track.uuid = soundUuid;
        return started;
    }

    public void stop() {
        isRound = false;
        UUID stopped = soundUuid;
        soundUuid = null;
        MusicPlayer.stopStream(stopped);
    }

    public void stopSyncRound() {
        stop();
    }

    public void callbackSyncPlayEnd(UUID finished, boolean killed) {
        new Thread(() -> {
            if (!finished.equals(soundUuid)) {
                return;
            }
            if (isRound && !killed) {
                Music next = playList.next();
                boolean started = playTrack(next);
                if (!isRound) {
                    return;
                }
                if (started) {
                    if (musicPlayerScreen != null) {
                        musicPlayerScreen.callbackPlayNext(next.musicPath);
                    }
                    return;
                }
            }
            isRound = false;
            soundUuid = null;
            musicName = null;
            playerName = null;
            if (musicPlayerScreen != null) {
                musicPlayerScreen.callbackPlayEnd();
            }
        }, "Concert music end").start();
    }

    public boolean isPlaying() {
        MusicSound sound = getSound();
        return isRound || sound != null && !sound.isStopped();
    }

    public static class PlayList {

        public Vec3 pos;
        private final List<Music> musicList = new ArrayList<>();
        private int select = 0;

        public PlayList(Vec3 pos, List<Path> musicList, Path selectMusic) {
            this.pos = pos;
            for (int index = 0; index < musicList.size(); index++) {
                this.musicList.add(new Music(musicList.get(index).getFileName().toString(), musicList.get(index), null));
                if (musicList.get(index).equals(selectMusic)) {
                    this.select = index;
                }
            }
        }

        public void setUuid(UUID uuid) {
            musicList.get(select).uuid = uuid;
        }

        public Music get() {
            return musicList.get(select);
        }

        public Music next() {
            select = (select + 1) % musicList.size();
            return musicList.get(select);
        }

    }

    public static class Music {

        public String musicName;
        public Path musicPath;
        public UUID uuid;

        public Music(String musicName, Path musicPath, UUID uuid) {
            this.musicName = musicName;
            this.musicPath = musicPath;
            this.uuid = uuid;
        }

    }

}
