package org.ywzj.midi.instrument.player;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.ywzj.midi.all.AllInstruments;
import org.ywzj.midi.custom.instrument.KeyboardInstrumentData;
import org.ywzj.midi.entity.InstrumentEntity;
import org.ywzj.midi.instrument.Instrument;
import org.ywzj.midi.instrument.receiver.MidiReceiver;
import org.ywzj.midi.pose.action.ConductorPose;
import org.ywzj.midi.util.ComponentUtils;

import javax.sound.midi.*;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;

public abstract class MidiPlayer {

    protected final Player operator;
    protected final List<Channel> channels = new ArrayList<>();
    private final NavigableMap<Long, Integer> tempoChanges = new TreeMap<>();
    private final NavigableMap<Double, Long> tempoTicks = new TreeMap<>();
    private final AtomicInteger requestedSeek = new AtomicInteger(-1);
    protected long durationMillis;
    private volatile long startedAt;
    private volatile long stoppedAt;
    protected final List<MidiEvent> allEvents = new ArrayList<>();
    protected volatile boolean isPlaying = false;
    protected int bpm = 0;
    protected double msPerTick = 0;
    protected long lastTick = 0;
    protected int step = 0;
    protected ConductorPose conductorPose;
    private ConductorDirector director;
    private int ticksPerBeat;
    private long halfBeat;
    private long deadlineNanos;
    private volatile Thread playbackThread;

    public MidiPlayer(Player operator) {
        this.operator = operator;
    }

    public boolean open(File file) {
        channels.clear();
        tempoChanges.clear();
        tempoTicks.clear();
        requestedSeek.set(-1);
        startedAt = 0;
        stoppedAt = 0;
        durationMillis = 0;
        director = null;
        allEvents.clear();
        isPlaying = false;
        try {
            Sequence sequence = MidiSystem.getSequence(file);
            Track[] tracks = sequence.getTracks();
            ticksPerBeat = Math.max(1, sequence.getResolution());
            tempoChanges.put(0L, 500000);
            for (Track track : tracks) {
                for (int i = 0; i < track.size(); i++) {
                    if (track.get(i).getMessage() instanceof MetaMessage metaMessage) {
                        if (metaMessage.getType() == 0x51) {
                            byte[] data = metaMessage.getData();
                            int microsecondsPerBeat = ((data[0] & 0xFF) << 16) | ((data[1] & 0xFF) << 8) | (data[2] & 0xFF);
                            if (microsecondsPerBeat > 0) {
                                tempoChanges.put(track.get(i).getTick(), microsecondsPerBeat);
                            }
                        }
                    }
                    allEvents.add(track.get(i));
                }
            }
            allEvents.sort(Comparator.comparingLong(MidiEvent::getTick));
            // 以实际经过的毫秒数索引变速点，休止和密集音符都按谱面时长计入进度。
            long previousTick = 0;
            double elapsed = 0;
            double tickMillis = 0;
            for (var change : tempoChanges.entrySet()) {
                elapsed += (change.getKey() - previousTick) * tickMillis;
                previousTick = change.getKey();
                tempoTicks.put(elapsed, previousTick);
                tickMillis = change.getValue() / (1000.0 * ticksPerBeat);
            }
            durationMillis = Math.round(elapsed + (sequence.getTickLength() - previousTick) * tickMillis);
            for (Track track : tracks) {
                Channel channel = new Channel(track);
                if (channel.isInstrument()) {
                    channels.add(channel);
                }
            }
            if (conductorPose != null) {
                director = new ConductorDirector(ticksPerBeat, channels.stream().map(channel -> channel.track).toList());
            }
            return true;
        } catch (Exception exception) {
            exception.printStackTrace();
            return false;
        }
    }

    public synchronized void play(int delaySeconds) {
        if (allEvents.isEmpty() || playbackThread != null) {
            return;
        }
        // 先发布播放状态，确保点击播放后即可停止，包括指挥倒计时期间。
        startedAt = 0;
        stoppedAt = 0;
        isPlaying = true;
        playbackThread = new Thread(() -> {
            try {
                countDown(delaySeconds);
                resetClock(0);
                startedAt = deadlineNanos;
                step = 0;
                while (isPlaying && step < allEvents.size()) {
                    long eventTick = allEvents.get(step).getTick();
                    // 独立调度预备拍，不向 MIDI 或瀑布流插入事件。
                    long pulse = director == null ? Long.MAX_VALUE : halfBeat * ticksPerBeat / 2;
                    long tick = Math.min(eventTick, pulse);
                    tickWait(tick);
                    if (!isPlaying || (operator.level().isClientSide && !operator.isAlive())) {
                        return;
                    }
                    int seek = requestedSeek.get();
                    if (seek >= 0) {
                        seekToTime(durationMillis * seek / 10000);
                        // 新时钟生效后再撤掉预览，跳转期间提交的新位置留给下一轮处理。
                        requestedSeek.compareAndSet(seek, -1);
                        continue;
                    }
                    lastTick = tick;
                    if (tick == pulse) {
                        updateConductorPose(tick);
                        halfBeat += ticksPerBeat == 1 ? 2 : 1;
                    }
                    if (tick < eventTick) {
                        continue;
                    }
                    for (Channel channel : channels) {
                        channel.tick(tick);
                    }
                    handleStep();
                    step += 1;
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } catch (Exception exception) {
                exception.printStackTrace();
            } finally {
                stoppedAt = Math.max(0, elapsedMillis());
                startedAt = 0;
                channels.forEach(Channel::reset);
                synchronized (this) {
                    isPlaying = false;
                    playbackThread = null;
                }
                endCallback();
            }
        }, "Concert MIDI playback");
        playbackThread.start();
    }

    public boolean isPlaybackActive() {
        return playbackThread != null;
    }

    public long getDurationMillis() {
        return durationMillis;
    }

    protected long elapsedMillis() {
        int seek = requestedSeek.get();
        if (seek >= 0) {
            return durationMillis * seek / 10000;
        }
        long start = startedAt;
        if (start == 0) {
            return isPlaying ? -1 : stoppedAt;
        }
        return Math.min(durationMillis, (System.nanoTime() - start) / 1_000_000);
    }

    public long getPosition() {
        return Math.max(0, elapsedMillis());
    }

    public void requestSeek(int position) {
        if (position >= 0 && position <= 10000 && durationMillis > 0) {
            requestedSeek.set(position);
            LockSupport.unpark(playbackThread);
        }
    }

    protected long tickAtTime(long millis) {
        if (tempoTicks.isEmpty()) {
            return 0;
        }
        var change = tempoTicks.floorEntry((double) millis);
        long startTick = change.getValue();
        return startTick + Math.round((millis - change.getKey()) * 1000 * ticksPerBeat / tempoChanges.get(startTick));
    }

    private void seekToTime(long millis) {
        long tick = tickAtTime(millis);
        for (Channel channel : channels) {
            channel.set(tick - 1);
        }
        step = 0;
        while (step < allEvents.size() && allEvents.get(step).getTick() < tick) {
            step++;
        }
        resetClock(tick);
        startedAt = deadlineNanos - millis * 1_000_000;
    }

    public void handleStep() {}

    public abstract void endCallback();

    protected boolean isConducting() {
        return true;
    }

    private void updateConductorPose(long tick) {
        if (!isConducting()) {
            director.reset();
            conductorPose.pause();
            return;
        }
        LivingEntity[] leads = new LivingEntity[channels.size()];
        for (int i = 0; i < channels.size(); i++) {
            Channel channel = channels.get(i);
            if (channel.isIgnoredByConductor() || channel.isMuted() || channel.volume <= 0) {
                continue;
            }
            var players = channel.getReceivers().values().stream().map(MidiReceiver::getPlayer)
                    .filter(p -> p != conductorPose.player && p.isAlive() && p.level() == conductorPose.player.level())
                    .toList();
            leads[i] = centralPlayer(players);
        }
        var direction = director.decide(tick, i -> leads[i] != null);
        if (direction == null) {
            conductorPose.pause();
            return;
        }
        LivingEntity lead = direction.part() == ConductorDirector.CENTER
                ? centralPlayer(Arrays.stream(leads).filter(Objects::nonNull).toList())
                : leads[direction.part()];
        conductorPose.update(bpm, direction.velocity(), lead);
    }

    // 使用距离组中心最近的实际乐手，客户端仍然只需接收一个实体 ID。
    private static LivingEntity centralPlayer(List<LivingEntity> players) {
        if (players.isEmpty()) {
            return null;
        }
        if (players.size() == 1) {
            return players.get(0);
        }
        Vec3 sum = Vec3.ZERO;
        for (LivingEntity player : players) {
            sum = sum.add(player.position());
        }
        Vec3 center = sum.scale(1.0 / players.size());
        return players.stream().min(Comparator.comparingDouble((LivingEntity p) -> p.distanceToSqr(center))
                .thenComparingInt(LivingEntity::getId)).orElse(null);
    }

    private void countDown(int seconds) {
        for (int i = seconds; isPlaying && i > 0; i--) {
            operator.sendSystemMessage(ComponentUtils.literal(i + ""));
            try {
                Thread.sleep(1000);
            } catch (Exception ignore) {}
        }
    }

    protected void resetClock(long tick) {
        lastTick = tick;
        setTempo(tempoChanges.floorEntry(tick).getValue());
        deadlineNanos = System.nanoTime();
        if (director != null) {
            director.reset();
            halfBeat = (2 * tick + ticksPerBeat - 1) / ticksPerBeat;
        }
    }

    private void setTempo(int microsecondsPerBeat) {
        bpm = Math.round(60000000.0f / microsecondsPerBeat);
        msPerTick = microsecondsPerBeat / (1000.0 * ticksPerBeat);
    }

    private void tickWait(long tick) throws InterruptedException {
        if (tick <= lastTick) {
            return;
        }
        // 使用同一截止时间，避免插入半拍唤醒时累计取整误差。新速度从变速点才生效。
        deadlineNanos += Math.round(msPerTick * (tick - lastTick) * 1_000_000);
        long remaining = deadlineNanos - System.nanoTime();
        // 长休止期间也能立即跳转，提前唤醒时继续按原截止时间等待。
        while (remaining > 0 && isPlaying && requestedSeek.get() < 0) {
            LockSupport.parkNanos(remaining);
            if (Thread.interrupted()) {
                throw new InterruptedException();
            }
            remaining = deadlineNanos - System.nanoTime();
        }
        Integer tempo = tempoChanges.get(tick);
        if (tempo != null) {
            setTempo(tempo);
        }
    }

    public synchronized void stopPlay() {
        isPlaying = false;
        if (playbackThread != null) {
            playbackThread.interrupt();
        }
    }

    public boolean isPlaying() {
        return isPlaying;
    }

    public List<Channel> getChannels() {
        return channels;
    }

    public static class Channel {

        public String instrumentName;
        public int channelId;
        private Instrument instrument;
        private volatile float volume;
        private volatile boolean ignoredByConductor;
        private volatile boolean muted;
        private int index = 0;
        private final Track track;
        private final ConcurrentHashMap<UUID, MidiReceiver> receivers = new ConcurrentHashMap<>();

        public Channel(Track track) {
            this.track = track;
            boolean isInstrument = false;
            String instrumentName = null;
            String soundbankName = null;
            for (int index = 0; index < track.size(); index++) {
                MidiMessage message = track.get(index).getMessage();
                if (message instanceof MetaMessage metaMessage) {
                    int type = metaMessage.getType();
                    if (type == 0x03) {
                        try {
                            instrumentName = new String(metaMessage.getData(), StandardCharsets.UTF_8);
                        } catch (Exception ignore) {}
                    }
                } else if (message instanceof ShortMessage shortMessage) {
                    isInstrument = true;
                    if (shortMessage.getCommand() == ShortMessage.PROGRAM_CHANGE) {
                        this.channelId = shortMessage.getChannel();
                        int program = shortMessage.getData1();
                        try {
                            Soundbank soundbank = MidiSystem.getSynthesizer().getDefaultSoundbank();
                            if (soundbank != null) {
                                javax.sound.midi.Instrument[] instruments = soundbank.getInstruments();
                                if (program >= 0 && program < instruments.length) {
                                    javax.sound.midi.Instrument instrument = instruments[program];
                                    soundbankName = instrument.getName();
                                }
                            }
                        } catch (Exception ignore) {}
                    }
                }
            }
            if (isInstrument) {
                if (instrumentName == null && soundbankName == null) {
                    this.instrumentName = "NA";
                } else {
                    this.instrumentName = instrumentName == null ? soundbankName : instrumentName;
                }
            }
        }

        public void use(Instrument instrument) {
            this.instrument = instrument;
        }

        public void volume(float volume) {
            this.volume = volume;
        }

        public boolean isIgnoredByConductor() {
            return ignoredByConductor;
        }

        public void setIgnoredByConductor(boolean ignored) {
            this.ignoredByConductor = ignored;
        }

        public boolean isMuted() {
            return muted;
        }

        public synchronized void setMuted(boolean muted) {
            if (this.muted == muted) {
                return;
            }
            this.muted = muted;
            if (muted) {
                receivers.values().forEach(MidiReceiver::releaseSoundingNotes);
            }
        }

        public void registerReceiver(LivingEntity player) {
            if (instrument == null) {
                return;
            }
            InstrumentEntity entity = findInstrumentEntity(player);
            MidiReceiver receiver = instrument.receiver(player, entity == null ? null : entity.position());
            // 同一轨共用一种乐器，发声时按已注册的乐手人数均分音量。
            receiver.setPerformerCountSupplier(receivers::size);
            if (entity != null) {
                // 只绑定数据包目标，保留实体交互界面的接收器。
                receiver.setInstrumentEntityId(entity.getId());
            }
            receivers.put(player.getUUID(), receiver);
        }

        private InstrumentEntity findInstrumentEntity(LivingEntity player) {
            if (instrument.isPortable()) {
                return null;
            }
            boolean keyboard = instrument.getData() instanceof KeyboardInstrumentData;
            return player.level().getEntitiesOfClass(InstrumentEntity.class, player.getBoundingBox().inflate(3), entity -> {
                if (!entity.isAlive() || player.distanceToSqr(entity) >= 9) {
                    return false;
                }
                var entityInstrumentId = entity.getInstrumentId();
                if (instrument.getInstrumentId().equals(entityInstrumentId)) {
                    return true;
                }
                // 钢琴外观可与通道音色不同，但共用键位布局。
                Instrument nearby = keyboard && entityInstrumentId != null ? AllInstruments.fromId(entityInstrumentId) : null;
                return nearby != null && nearby.getData() instanceof KeyboardInstrumentData;
            }).stream().min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
        }

        public void registerReceiver(MidiReceiver receiver) {
            receivers.put(receiver.getPlayer().getUUID(), receiver);
        }

        public void clearReceiver() {
            receivers.values().forEach(MidiReceiver::stopAllKeys);
            receivers.clear();
        }

        public ConcurrentHashMap<UUID, MidiReceiver> getReceivers() {
            return receivers;
        }

        public void tick(long tick) {
            if (index == track.size()) {
                return;
            }
            while (index < track.size() && track.get(index).getTick() <= tick) {
                MidiMessage message = track.get(index).getMessage();
                if (message instanceof ShortMessage shortMessage) {
                    if (shortMessage.getCommand() == ShortMessage.NOTE_ON) {
                        try {
                            ShortMessage volShortMessage = (ShortMessage) shortMessage.clone();
                            volShortMessage.setMessage(shortMessage.getCommand(), shortMessage.getChannel(), shortMessage.getData1(), (int) (shortMessage.getData2() * volume));
                            message = volShortMessage;
                        } catch (Exception exception) {
                            exception.printStackTrace();
                        }
                    }
                }
                sendAll(message, tick);
                index += 1;
            }
        }

        public synchronized void sendAll(MidiMessage message, long tick) {
            // 静音期间继续同步踏板、音色和松键事件，恢复后从下一次按键发声。
            if (muted && message instanceof ShortMessage note && note.getCommand() == ShortMessage.NOTE_ON && note.getData2() > 0) {
                return;
            }
            receivers.values().forEach(receiver -> {
                if (receiver.useLoop()) {
                    receiver.send(message, tick, 0);
                } else {
                    receiver.send(message, tick, 50);
                }
            });
        }

        public synchronized void set(long tick) {
            receivers.values().forEach(MidiReceiver::stopAllKeys);
            index = 0;
            while (index < track.size() && track.get(index).getTick() <= tick) {
                MidiEvent event = track.get(index);
                if (event.getMessage() instanceof ShortMessage shortMessage) {
                    if (shortMessage.getCommand() == ShortMessage.PROGRAM_CHANGE) {
                        sendAll(shortMessage, event.getTick());
                    }
                }
                index += 1;
            }
        }

        public synchronized void reset() {
            index = 0;
            receivers.values().forEach(MidiReceiver::stopAllKeys);
        }

        public boolean isInstrument() {
            return instrumentName != null;
        }

    }

}
