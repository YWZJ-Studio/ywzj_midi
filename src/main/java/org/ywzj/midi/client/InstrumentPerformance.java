package org.ywzj.midi.client;

import net.minecraft.world.entity.LivingEntity;
import org.ywzj.midi.entity.InstrumentEntity;
import org.ywzj.midi.instrument.Instrument;
import org.ywzj.midi.network.message.CPlayNote;
import org.ywzj.midi.pose.PoseManager;
import org.ywzj.midi.script.MidiPerformanceContext;
import org.ywzj.midi.script.MidiScriptPoseProvider;

import java.util.*;

class InstrumentPerformance {

    private static final int MAX_CATCH_UP = 12;
    private static final MidiScriptPoseProvider SCRIPTS = MidiScriptPoseProvider.getInstance();

    final LivingEntity player;
    final Instrument instrument;
    final int instrumentEntityId;
    final Map<UUID, Integer> keys = new LinkedHashMap<>();
    private final MidiPerformanceContext context = new MidiPerformanceContext();
    private final Set<UUID> attacks = new HashSet<>();
    private final List<UUID> pendingReleases = new ArrayList<>();
    private List<Integer> displayedKeys = List.of();
    private boolean waitingForEntity;
    private boolean showing;

    InstrumentPerformance(LivingEntity player, Instrument instrument, int instrumentEntityId) {
        this.player = player;
        this.instrument = instrument;
        this.instrumentEntityId = instrumentEntityId;
        context.setInstrumentId(instrument.getInstrumentId());
        context.setNotes(List.of());
    }

    boolean matches(Instrument instrument, int entityId) {
        return this.instrument == instrument && instrumentEntityId == entityId;
    }

    void press(CPlayNote message, long now) {
        if (message.action != CPlayNote.Action.HIT) {
            keys.put(message.uuid, message.key);
            attacks.add(message.uuid);
        }
        context.setReleasedNote(-1);
        context.setNote(message.key);
        context.setVelocity(message.velocity);
        context.setInt("variantId", message.variantId);
        prepareEvent(now);
        SCRIPTS.onNoteOn(context);
    }

    void release(UUID uuid, long now) {
        // 同一帧内按下又松开的短音，先显示按下时的姿势。
        if (attacks.contains(uuid)) {
            pendingReleases.add(uuid);
            return;
        }
        Integer note = keys.remove(uuid);
        if (note == null) {
            return;
        }
        context.setReleasedNote(note);
        prepareEvent(now);
        SCRIPTS.onNoteOff(context);
    }

    private void prepareEvent(long now) {
        context.setTick(now);
        context.setNotes(keys.values().stream().distinct().sorted().toList());
        var entity = instrumentEntityId < 0 ? null : player.level().getEntity(instrumentEntityId);
        context.setDistance(entity == null ? 0 : player.distanceTo(entity));
    }

    boolean update(long now) {
        syncNotes();
        // 掉帧时按脚本的时间间隔补帧，避免长时间暂停后阻塞渲染。
        for (int i = 0; i < MAX_CATCH_UP && context.beginFrame(now); i++) {
            var pose = SCRIPTS.computePlayPose(instrument, context);
            if (pose != null) {
                pose.setInstrumentEntityId(instrumentEntityId);
                pose.setNotes(instrument.getInstrumentId(), context.getPoseNotes());
                PoseManager.push(player.getUUID(), pose);
                showing = true;
            }
            context.advance(now);
        }
        context.skipBacklog(now);
        attacks.clear();
        if (!pendingReleases.isEmpty()) {
            for (UUID uuid : pendingReleases) release(uuid, now);
            pendingReleases.clear();
            // 同帧短音只保留演奏动作，渲染前就要松开琴键。
            syncNotes();
        }
        if (!context.finished(now)) {
            return true;
        }
        if (showing) {
            PoseManager.clearClientCache(player.getUUID());
            showing = false;
        }
        return !keys.isEmpty();
    }

    private void syncNotes() {
        if (!displayedKeys.equals(context.getNotes())) {
            displayedKeys = context.getNotes();
            waitingForEntity = instrumentEntityId >= 0;
            // 保留收手前的姿势，同时让联动模型收到最后一次松键。
            if (displayedKeys.isEmpty() && showing) {
                var last = PoseManager.getCache(player.getUUID());
                if (last != null && instrument.getInstrumentId().equals(last.instrumentId)) {
                    var pose = new PoseManager.PlayPose(last);
                    pose.setNotes(last.instrumentId, displayedKeys);
                    PoseManager.push(player.getUUID(), pose);
                }
            }
        }
        if (waitingForEntity && player.level().getEntity(instrumentEntityId) instanceof InstrumentEntity entity) {
            entity.setActiveNotes(ClientPerformance.keysFor(instrumentEntityId));
            waitingForEntity = false;
        }
    }

    List<Integer> displayedKeys() {
        return displayedKeys;
    }

    void clear() {
        PoseManager.clearClientCache(player.getUUID());
        if (instrumentEntityId >= 0 && player.level().getEntity(instrumentEntityId) instanceof InstrumentEntity entity) {
            entity.setActiveNotes(ClientPerformance.keysFor(instrumentEntityId));
        }
    }

}
