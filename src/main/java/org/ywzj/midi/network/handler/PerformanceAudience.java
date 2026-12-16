package org.ywzj.midi.network.handler;

import net.minecraft.Util;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import org.ywzj.midi.YwzjMidi;
import org.ywzj.midi.all.AllInstruments;
import org.ywzj.midi.network.Channel;
import org.ywzj.midi.network.message.CConduct;
import org.ywzj.midi.network.message.CPlayNote;
import org.ywzj.midi.network.message.SConduct;
import org.ywzj.midi.network.message.SPlayNote;

import java.util.*;

@Mod.EventBusSubscriber(modid = YwzjMidi.MOD_ID)
public class PerformanceAudience {

    private static final Map<UUID, PerformanceAudience> NOTES = new HashMap<>();
    private static final Map<Integer, PerformanceAudience> CONDUCTORS = new HashMap<>();
    private final Set<ServerPlayer> listeners = new HashSet<>();
    private final LivingEntity performer;
    private final ServerPlayer sender;
    private final ServerLevel level;
    private final Vec3 position;
    private final long startedAt = Util.getMillis();
    private final CPlayNote note;
    private final CConduct conductor;
    private boolean syncOnEntry = true;

    private PerformanceAudience(LivingEntity performer, ServerPlayer sender, CPlayNote note, CConduct conductor) {
        this.performer = performer;
        this.sender = sender;
        this.level = (ServerLevel) performer.level();
        this.note = note;
        this.conductor = conductor;
        this.position = note == null ? null : new Vec3(note.x, note.y, note.z);
    }

    static void note(LivingEntity source, CPlayNote message, boolean fromClient) {
        if (!message.hasNote()) {
            PerformanceAudience audience = NOTES.get(message.uuid);
            if (audience == null || (fromClient && audience.sender != source)) {
                return;
            }
            audience.broadcast(new SPlayNote(message));
            if (message.action == CPlayNote.Action.STOP) {
                NOTES.remove(message.uuid);
            } else {
                audience.syncOnEntry = false;
            }
            return;
        }
        if (NOTES.containsKey(message.uuid) || source.isRemoved()) {
            return;
        }
        // 指挥台可把声部分配给附近的其他乐手，发包者和演奏者可能不同。
        if (!(source.level().getEntity(message.performerId) instanceof LivingEntity performer)) {
            return;
        }
        if (fromClient && source.distanceToSqr(performer) > 64 * 64) {
            return;
        }
        var instrument = AllInstruments.fromId(message.instrumentId);
        if (instrument == null || message.key < 0 || message.key > 127 || message.note < 0 || message.note > 127 || message.velocity < 0 || message.velocity > 127 || message.delay < 0 || message.delay > 1000) {
            return;
        }
        boolean percussion = instrument.getFamily() == AllInstruments.Family.PERCUSSION;
        if (message.action == CPlayNote.Action.HIT && !percussion) {
            return;
        }
        PerformanceAudience audience = new PerformanceAudience(performer, fromClient ? (ServerPlayer) source : null, message, null);
        if (!audience.refresh(true)) {
            return;
        }
        // 直接敲击方块没有对应的停音事件，不保留一次性击打。
        if (message.action == CPlayNote.Action.HIT) {
            return;
        }
        audience.syncOnEntry = !percussion && instrument.getFamily() != AllInstruments.Family.PLUCKED
                && (instrument.getFamily() != AllInstruments.Family.STRING || instrument.getVariant(message.variantId).isLoop());
        NOTES.put(message.uuid, audience);
    }

    static void conduct(LivingEntity player, CConduct message, boolean fromClient) {
        PerformanceAudience previous = CONDUCTORS.remove(message.entityId);
        if (message.bpm == 0) {
            if (previous != null) {
                previous.broadcast(new SConduct(message, 0));
            }
            return;
        }
        PerformanceAudience audience = new PerformanceAudience(player, fromClient ? (ServerPlayer) player : null, null, message);
        if (previous != null) {
            audience.listeners.addAll(previous.listeners);
        }
        if (audience.refresh(true)) {
            CONDUCTORS.put(message.entityId, audience);
        }
    }

    private void broadcast(Object message) {
        for (ServerPlayer listener : listeners) send(listener, message);
    }

    private static void send(ServerPlayer listener, Object message) {
        Channel.CHANNEL.send(PacketDistributor.PLAYER.with(() -> listener), message);
    }

    private Object stopMessage() {
        if (note != null) {
            return new SPlayNote(new CPlayNote(note.uuid));
        }
        return new SConduct(new CConduct(performer.getId(), 0, 0, -1, 0), 0);
    }

    private boolean refresh(boolean initial) {
        if (!performer.isAlive() || performer.level() != level || sender != null && (sender.isRemoved() || sender.level() != level)) {
            broadcast(stopMessage());
            return false;
        }
        Vec3 origin = position == null || !initial && note.instrumentEntityId < 0 ? performer.position() : position;
        listeners.removeIf(listener -> {
            if (listener.isRemoved()) {
                return true;
            }
            if (listener.level() == level && listener.position().distanceToSqr(origin) < 64 * 64) {
                return false;
            }
            send(listener, stopMessage());
            return true;
        });
        if (!syncOnEntry) {
            return true;
        }
        for (ServerPlayer listener : level.players()) {
            if (listener == sender || listener.position().distanceToSqr(origin) >= 64 * 64) {
                continue;
            }
            if (!listeners.add(listener) && !initial) {
                continue;
            }
            if (note == null) {
                send(listener, new SConduct(conductor, Util.getMillis() - startedAt));
            } else {
                SPlayNote message = new SPlayNote(note);
                // 中途进入范围时只恢复按键和手位，不重新播放起音。
                if (!initial) {
                    message.action = CPlayNote.Action.SYNC;
                }
                send(listener, message);
            }
        }
        return true;
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.getServer().getTickCount() % 10 != 0) {
            return;
        }
        NOTES.values().removeIf(audience -> !audience.refresh(false));
        CONDUCTORS.values().removeIf(audience -> !audience.refresh(false));
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        NOTES.clear();
        CONDUCTORS.clear();
    }

}
