package org.ywzj.midi.instrument.receiver;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.ywzj.midi.audio.NotePlayer;
import org.ywzj.midi.instrument.Instrument;
import org.ywzj.midi.pose.PoseManager;

import javax.sound.midi.*;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntSupplier;

public abstract class MidiReceiver implements Receiver {

    protected final ConcurrentHashMap<Integer, UUID> playedKeys = new ConcurrentHashMap<>();
    protected final Boolean portable;
    protected final LivingEntity player;
    protected final Vec3 pos;
    protected final Instrument instrument;
    protected MidiDevice.Info info;
    protected MidiDevice midiInputDevice;
    protected boolean pedal = false;
    protected final HashSet<UUID> inPedalKeys = new HashSet<>();
    protected int variantId = 0;
    protected int cc7Data = 127;
    protected float volume = 1f;
    private int instrumentEntityId = -1;
    private IntSupplier performerCount = () -> 1;

    public MidiReceiver(Instrument instrument, LivingEntity player, Vec3 pos) {
        this.portable = instrument.isPortable();
        this.player = player;
        this.pos = pos == null ? this.player.position() : pos;
        this.instrument = instrument;
    }

    public Set<Integer> getPlayedNotes() {
        if (playedKeys.isEmpty()) {
            return Collections.emptySet();
        }
        return Set.copyOf(playedKeys.keySet());
    }

    public boolean initDevice(MidiDevice.Info info) {
        this.info = info;
        try {
            closeDevice();
            midiInputDevice = MidiSystem.getMidiDevice(info);
            midiInputDevice.open();
            midiInputDevice.getTransmitter().setReceiver(this);
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            midiInputDevice = null;
            return false;
        }
    }

    public void closeDevice() {
        if (midiInputDevice != null) {
            midiInputDevice.close();
            stopAllKeys();
        }
    }

    public void playNote(int note, int velocity, int delay) {
        playNote(0, note, velocity, delay);
    }

    public void playNote(int variantId, int note, int velocity, int delay) {
        playMappedNote(variantId, note, note, velocity, delay);
    }

    protected void playMappedNote(int variantId, int key, int sampleNote, int velocity, int delay) {
        UUID previous = playedKeys.remove(key);
        if (previous != null) {
            NotePlayer.stopNote(previous, player);
        }
        UUID uuid = UUID.randomUUID();
        NotePlayer.playNote(uuid, portable ? player.position() : pos, instrument, variantId, sampleNote, velocity, delay,
                player, performerCount.getAsInt(), key, instrumentEntityId);
        playedKeys.put(key, uuid);
    }

    public void stopNote(int note) {
        UUID uuid = playedKeys.remove(note);
        if (uuid != null) {
            if (pedal) {
                inPedalKeys.add(uuid);
                NotePlayer.releaseKey(uuid, player);
            } else {
                NotePlayer.stopNote(uuid, player);
            }
        }
    }

    public void commandChange(int data1, int data2) {
        if (data1 == 7 || data1 == 11) {
            volume = (float) data2 / 127;
            float scale = cc7Data > 0 ? (float) data2 / cc7Data : volume;
            playedKeys.values().forEach(uuid -> NotePlayer.changeNote(uuid, scale, player));
            cc7Data = data2;
        } else if (data1 == 64) {
            if (data2 > 25) {
                pedal = true;
            } else {
                pedal = false;
                inPedalKeys.forEach(noteUuid -> NotePlayer.stopNote(noteUuid, player));
                inPedalKeys.clear();
            }
        }
    }

    public void stopPose() {
        clearPose();
    }

    public MidiDevice getMidiInputDevice() {
        return midiInputDevice;
    }

    public LivingEntity getPlayer() {
        return player;
    }

    public boolean useLoop() {
        return instrument.getVariant(variantId).isLoop();
    }

    public void setInstrumentEntityId(int instrumentEntityId) {
        this.instrumentEntityId = instrumentEntityId;
    }

    public void setPerformerCountSupplier(IntSupplier performerCount) {
        this.performerCount = performerCount;
    }

    protected void publish(PoseManager.PlayPose pose) {
        if (pose != null) {
            pose.setInstrumentEntityId(instrumentEntityId);
        }
        PoseManager.publish(player, pose);
    }

    protected void publish(PoseManager.PlayPose pose, Instrument instrument, java.util.List<Integer> notes) {
        if (pose != null) {
            pose.setInstrumentEntityId(instrumentEntityId);
        }
        PoseManager.publish(player, pose, instrument, notes);
    }

    protected void clearPose() {
        PoseManager.PlayPose pose = new PoseManager.PlayPose();
        pose.setNotes(instrument.getInstrumentId(), Collections.emptyList());
        publish(pose);
    }

    @Override
    public void send(MidiMessage message, long timeStamp) {
        this.send(message, timeStamp, 0);
    }

    public void send(MidiMessage message, long timeStamp, int delay) {
        if (!(message instanceof ShortMessage note)) {
            return;
        }
        int key = note.getData1();
        int value = note.getData2();
        switch (note.getCommand()) {
            case ShortMessage.NOTE_ON -> {
                if (value == 0) {
                    stopNote(key);
                } else {
                    playNote(variantId, key, value, delay);
                }
            }
            case ShortMessage.NOTE_OFF -> stopNote(key);
            case ShortMessage.CONTROL_CHANGE -> commandChange(key, value);
        }
    }

    public void releaseSoundingNotes() {
        playedKeys.values().forEach(noteUuid -> NotePlayer.stopNote(noteUuid, player));
        playedKeys.clear();
        inPedalKeys.forEach(noteUuid -> NotePlayer.stopNote(noteUuid, player));
        inPedalKeys.clear();
    }

    public void stopAllKeys() {
        releaseSoundingNotes();
        pedal = false;
        variantId = 0;
    }

    @Override
    public void close() {
        closeDevice();
    }

}
