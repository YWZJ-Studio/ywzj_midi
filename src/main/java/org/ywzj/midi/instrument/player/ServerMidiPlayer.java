package org.ywzj.midi.instrument.player;

import com.google.common.reflect.TypeToken;
import com.google.gson.Gson;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import org.ywzj.midi.YwzjMidi;
import org.ywzj.midi.all.AllInstruments;
import org.ywzj.midi.entity.FakePlayerEntity;
import org.ywzj.midi.network.message.CPlayMidi;
import org.ywzj.midi.pose.action.ConductorPose;
import org.ywzj.midi.storage.ConductorConfig;
import org.ywzj.midi.storage.MidiFiles;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

public class ServerMidiPlayer extends MidiPlayer {

    private static final Gson GSON = new Gson();
    private static int nextTrackId;
    private final FakePlayerEntity conductor;
    private final MinecraftServer server;
    private List<String> midPlayList;
    private List<String> configList;
    private int playIndex;
    private int trackId;
    private long seekId;
    private boolean loop;
    private boolean loading;

    public ServerMidiPlayer(Player operator, FakePlayerEntity conductor) {
        super(operator);
        this.conductor = conductor;
        this.server = conductor.getServer();
        this.conductorPose = new ConductorPose(conductor);
    }

    public void init(CPlayMidi message) {
        var type = new TypeToken<List<String>>(){}.getType();
        midPlayList = GSON.fromJson(message.midFileNames, type);
        configList = GSON.fromJson(message.configs, type);
        if (midPlayList == null || midPlayList.isEmpty() || midPlayList.size() > 42 || configList == null || configList.size() != midPlayList.size()) {
            return;
        }
        for (String name : midPlayList) {
            if (name == null || !name.endsWith(".mid") || name.contains("/") || name.contains("\\") || name.contains(":")) {
                return;
            }
        }
        if (conductor.serverMidiPlayer != null) {
            conductor.serverMidiPlayer.stopPlay();
        }
        conductor.serverMidiPlayer = this;
        task(3);
    }

    private void task(int delaySeconds) {
        String name = midPlayList.get(playIndex);
        String config = configList.get(playIndex);
        trackId = ++nextTrackId;
        seekId = 0;
        loading = true;
        syncPlayback();
        // 文件包排在播放命令前。后台解析曲谱，返回服务器线程后再查找乐手。
        CompletableFuture.supplyAsync(() -> {
            var midConfig = GSON.fromJson(config, ConductorConfig.MidConfig.class);
            if (midConfig == null || midConfig.getChannelUnits() == null || !open(MidiFiles.MID_PATH.toPath().resolve(name).toFile()) || channels.isEmpty() || durationMillis <= 0) {
                return null;
            }
            return midConfig;
        }).whenCompleteAsync((midConfig, error) -> {
            if (conductor.serverMidiPlayer != this) {
                return;
            }
            if (midConfig == null || !conductor.isAlive()) {
                YwzjMidi.LOGGER.warn("Could not load concert piece {}", name, error);
                stopPlay();
                return;
            }
            bindPlayers(midConfig);
            loading = false;
            play(delaySeconds);
            syncPlayback();
        }, server);
    }

    private void bindPlayers(ConductorConfig.MidConfig midConfig) {
        List<LivingEntity> players = conductor.level().getEntities(conductor,
                new AABB(conductor.getX()-32.0D, conductor.getY()-32.0D, conductor.getZ()-32.0D, conductor.getX()+32.0D, conductor.getY()+32.0D, conductor.getZ()+32.0D))
                .stream()
                .filter(entity -> entity instanceof Player || entity instanceof FakePlayerEntity)
                .map(entity -> (LivingEntity) entity)
                .collect(Collectors.toList());
        List<MidiPlayer.Channel> channels = getChannels();
        for (int index = 0; index < channels.size(); index++) {
            if (midConfig.getChannelUnits().size() > index) {
                ConductorConfig.ChannelUnit unit = midConfig.getChannelUnits().get(index);
                if (unit == null) {
                    continue;
                }
                List<LivingEntity> targetPlayers = players.stream()
                        .filter(p -> unit.getPlayerNames().contains(p.getName().getString()))
                        .collect(Collectors.toList());
                if (targetPlayers.isEmpty()) {
                    targetPlayers.add(conductor);
                }
                var id = unit.getInstrumentIdAsResourceLocation();
                channels.get(index).use(id == null ? null : AllInstruments.fromId(id));
                channels.get(index).volume((float) unit.getVol() / 127);
                channels.get(index).setIgnoredByConductor(unit.isIgnoredByConductor());
                channels.get(index).setMuted(unit.isMuted());
                channels.get(index).clearReceiver();
                for (LivingEntity p : targetPlayers) {
                    channels.get(index).registerReceiver(p);
                }
            }
        }
    }

    @Override
    public long getPosition() {
        return loading ? -1 : elapsedMillis();
    }

    private void syncPlayback() {
        CompoundTag playback = new CompoundTag();
        playback.putInt("TrackId", trackId);
        playback.putLong("SeekId", seekId);
        playback.putString("Name", midPlayList.get(playIndex));
        playback.putInt("Index", playIndex + 1);
        playback.putInt("Count", midPlayList.size());
        playback.putBoolean("Loop", loop);
        playback.putLong("Duration", loading ? 0 : durationMillis);
        conductor.getEntityData().set(FakePlayerEntity.PLAYBACK, playback);
        conductor.getEntityData().set(FakePlayerEntity.POSITION, getPosition());
    }

    public void seek(int trackId, int position, long seekId) {
        if (this.trackId != trackId || loading || !isPlaying() || getPosition() < 0 || position < 0 || position > 10000) {
            return;
        }
        requestSeek(position);
        this.seekId = seekId;
        syncPlayback();
    }

    public void toggleLoop() {
        loop = !loop;
        syncPlayback();
    }

    @Override
    public void endCallback() {
        conductorPose.stop();
        server.execute(() -> {
            if (conductor.serverMidiPlayer != this) {
                return;
            }
            if (playIndex + 1 == midPlayList.size() && !loop) {
                stopPlay();
                return;
            }
            playIndex = (playIndex + 1) % midPlayList.size();
            task(0);
        });
    }

    @Override
    public void stopPlay() {
        if (conductor.serverMidiPlayer == this) {
            conductor.serverMidiPlayer = null;
            conductor.getEntityData().set(FakePlayerEntity.PLAYBACK, new CompoundTag());
            conductor.getEntityData().set(FakePlayerEntity.POSITION, -1L);
        }
        super.stopPlay();
    }

}
