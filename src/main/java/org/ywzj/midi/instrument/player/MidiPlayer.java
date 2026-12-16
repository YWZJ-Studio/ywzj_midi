package org.ywzj.midi.instrument.player;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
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

public abstract class MidiPlayer {

    protected final Player operator;
    protected final List<Channel> channels = new LinkedList<>();
    protected final HashMap<Long, Integer> bpmChanges = new HashMap<>();
    protected final HashMap<Long, Double> msPerTickChanges = new HashMap<>();
    protected final List<MidiEvent> allEvents = new ArrayList<>();
    protected volatile boolean isPlaying = false;
    protected int bpm = 0;
    protected double msPerTick = 0;
    protected long lastTick = 0;
    protected int step = 0;
    protected final ConcurrentHashMap<Channel, HashMap<Integer, Integer>> channelPlayingNotes = new ConcurrentHashMap<>();
    private volatile Thread playbackThread;

    public MidiPlayer(Player operator) {
        this.operator = operator;
    }

    public boolean open(File file) {
        channels.clear();
        msPerTickChanges.clear();
        allEvents.clear();
        isPlaying = false;
        try {
            Sequence sequence = MidiSystem.getSequence(file);
            Track[] tracks = sequence.getTracks();
            int ticksPerBeat = sequence.getResolution();
            for (Track track : tracks) {
                for (int i = 0; i < track.size(); i++) {
                    if (track.get(i).getMessage() instanceof MetaMessage metaMessage) {
                        if (metaMessage.getType() == 0x51) {
                            byte[] data = metaMessage.getData();
                            int microsecondsPerBeat = ((data[0] & 0xFF) << 16) | ((data[1] & 0xFF) << 8) | (data[2] & 0xFF);
                            int bpm = Math.round(60000000.0f / microsecondsPerBeat);
                            double msPerTick = 60000.0 / (bpm * ticksPerBeat);
                            bpmChanges.put(track.get(i).getTick(), bpm);
                            msPerTickChanges.put(track.get(i).getTick(), msPerTick);
                        }
                    }
                    allEvents.add(track.get(i));
                }
            }
            allEvents.sort(Comparator.comparingLong(MidiEvent::getTick));
            for (Track track : tracks) {
                Channel channel = new Channel(track);
                if (channel.isInstrument()) {
                    channels.add(channel);
                }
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
        isPlaying = true;
        playbackThread = new Thread(() -> {
            try {
                countDown(delaySeconds);
                channelPlayingNotes.clear();
                msPerTick = 0;
                lastTick = 0;
                step = 0;
                while (isPlaying && step < allEvents.size()) {
                    MidiEvent event = allEvents.get(step);
                    tickWait(event);
                    if (!isPlaying || (operator.level().isClientSide && !operator.isAlive())) {
                        return;
                    }
                    for (Channel channel : channels) {
                        channel.tick(event.getTick(), channelPlayingNotes);
                    }
                    lastTick = event.getTick();
                    handleStep();
                    step += 1;
                }
            } catch (Exception exception) {
                exception.printStackTrace();
            } finally {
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

    public abstract void handleStep();

    public abstract void endCallback();

    protected void updateConductorPose(ConductorPose pose) {
        int activeParts = 0;
        int maxVelocity = 0;
        LivingEntity lead = null;
        // 仅在选择指挥目标时过滤，重新启用声部时仍能读取正在持续的音符。
        for (var entry : channelPlayingNotes.entrySet()) {
            Channel channel = entry.getKey();
            if (channel.isIgnoredByConductor() || entry.getValue().isEmpty()) {
                continue;
            }
            activeParts++;
            int velocity = Collections.max(entry.getValue().values());
            if (velocity > maxVelocity) {
                maxVelocity = velocity;
                lead = channel.getReceivers().values().stream().findFirst().map(MidiReceiver::getPlayer).orElse(null);
            }
        }
        if (activeParts >= 2) {
            pose.update(bpm, maxVelocity, lead);
        } else {
            pose.pause();
        }
    }

    private void countDown(int seconds) {
        for (int i = seconds; isPlaying && i > 0; i--) {
            operator.sendSystemMessage(ComponentUtils.literal(i + ""));
            try {
                Thread.sleep(1000);
            } catch (Exception ignore) {}
        }
    }

    private void tickWait(MidiEvent event) {
        if (msPerTickChanges.get(event.getTick()) != null) {
            bpm = bpmChanges.get(event.getTick());
            msPerTick = msPerTickChanges.get(event.getTick());
        }
        long deltaTick = event.getTick() - lastTick;
        if (deltaTick > 0) {
            try {
                Thread.sleep((long) (msPerTick * deltaTick));
            } catch (Exception ignore) {}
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

        public void tick(long tick, ConcurrentHashMap<Channel, HashMap<Integer, Integer>> channelPlayingNotes) {
            HashMap<Integer, Integer> notesAndVelocity = channelPlayingNotes.getOrDefault(this, new HashMap<>());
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
                            if (shortMessage.getData2() > 0) {
                                notesAndVelocity.put(shortMessage.getData1(), shortMessage.getData2());
                            } else {
                                notesAndVelocity.remove(shortMessage.getData1());
                            }
                        } catch (Exception exception) {
                            exception.printStackTrace();
                        }
                    } else if (shortMessage.getCommand() == ShortMessage.NOTE_OFF) {
                        notesAndVelocity.remove(shortMessage.getData1());
                    }
                }
                sendAll(message, tick);
                index += 1;
            }
            if (notesAndVelocity.size() > 0) {
                channelPlayingNotes.put(this, notesAndVelocity);
            } else {
                channelPlayingNotes.remove(this);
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
