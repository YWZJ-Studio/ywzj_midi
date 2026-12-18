package org.ywzj.midi.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.ywzj.midi.YwzjMidi;
import org.ywzj.midi.all.AllInstruments;
import org.ywzj.midi.instrument.Instrument;
import org.ywzj.midi.network.message.CConduct;
import org.ywzj.midi.network.message.CPlayNote;
import org.ywzj.midi.pose.PoseManager;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = YwzjMidi.MOD_ID, value = Dist.CLIENT)
public class ClientPerformance {

    private static final Map<Integer, InstrumentPerformance> PERFORMERS = new HashMap<>();
    private static final Map<UUID, InstrumentPerformance> PRESSED = new HashMap<>();
    private static final Map<Integer, ClientConductor> CONDUCTORS = new HashMap<>();
    private static final Map<UUID, CPlayNote> WAITING_NOTES = new HashMap<>();
    private static final Map<Integer, CConduct> WAITING_CONDUCTORS = new HashMap<>();

    public static void press(CPlayNote message, Instrument instrument) {
        var level = Minecraft.getInstance().level;
        if (level == null || instrument == null || PRESSED.containsKey(message.uuid)) {
            return;
        }
        if (!(level.getEntity(message.performerId) instanceof LivingEntity player)) {
            // 进入范围时补发的状态可能比实体先到，松键时一并取消等待。
            if (message.action == CPlayNote.Action.SYNC) {
                WAITING_NOTES.put(message.uuid, message);
            }
            return;
        }
        InstrumentPerformance performance = PERFORMERS.get(message.performerId);
        if (performance == null || performance.player != player || !performance.matches(instrument, message.instrumentEntityId)) {
            if (performance != null) {
                PERFORMERS.remove(message.performerId);
                remove(performance);
            }
            performance = new InstrumentPerformance(player, instrument, message.instrumentEntityId);
            PERFORMERS.put(message.performerId, performance);
        }
        performance.press(message, Util.getMillis());
        if (performance.keys.containsKey(message.uuid)) {
            PRESSED.put(message.uuid, performance);
        }
    }

    public static void release(UUID uuid) {
        WAITING_NOTES.remove(uuid);
        InstrumentPerformance performance = PRESSED.remove(uuid);
        if (performance != null) {
            performance.release(uuid, Util.getMillis());
        }
    }

    static List<Integer> keysFor(int instrumentEntityId) {
        return PERFORMERS.values().stream()
                .filter(performance -> performance.instrumentEntityId == instrumentEntityId)
                .flatMap(performance -> performance.displayedKeys().stream())
                .distinct().toList();
    }

    private static void remove(InstrumentPerformance performance) {
        performance.keys.keySet().forEach(PRESSED::remove);
        performance.clear();
    }

    public static void conduct(CConduct message) {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        WAITING_CONDUCTORS.remove(message.entityId);
        if (message.bpm == 0) {
            ClientConductor previous = CONDUCTORS.remove(message.entityId);
            if (previous != null) {
                PoseManager.clearClientCache(previous.player.getUUID());
            }
        } else if (level.getEntity(message.entityId) instanceof LivingEntity player) {
            conduct(player, message);
        } else {
            WAITING_CONDUCTORS.put(message.entityId, message);
        }
    }

    private static void conduct(LivingEntity player, CConduct message) {
        ClientConductor conductor = CONDUCTORS.get(message.entityId);
        if (conductor == null || conductor.player != player) {
            CONDUCTORS.put(message.entityId, new ClientConductor(player, message));
        } else {
            conductor.conduct(message);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        WAITING_NOTES.values().removeIf(message -> {
            if (!(level.getEntity(message.performerId) instanceof LivingEntity)) {
                return false;
            }
            press(message, AllInstruments.fromId(message.instrumentId));
            return true;
        });
        WAITING_CONDUCTORS.values().removeIf(message -> {
            if (!(level.getEntity(message.entityId) instanceof LivingEntity player)) {
                return false;
            }
            conduct(player, message);
            return true;
        });
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START || Minecraft.getInstance().level == null) {
            return;
        }
        long now = Util.getMillis();
        var iterator = PERFORMERS.values().iterator();
        while (iterator.hasNext()) {
            var performance = iterator.next();
            if (!performance.player.isAlive() || !performance.update(now)) {
                iterator.remove();
                remove(performance);
            }
        }
        CONDUCTORS.values().removeIf(conductor -> {
            if (!conductor.player.isAlive()) {
                PoseManager.clearClientCache(conductor.player.getUUID());
                return true;
            }
            conductor.update(now);
            return false;
        });
    }

    @SubscribeEvent
    public static void onUnload(LevelEvent.Unload event) {
        if (!event.getLevel().isClientSide()) {
            return;
        }
        PERFORMERS.clear();
        PRESSED.clear();
        CONDUCTORS.clear();
        WAITING_NOTES.clear();
        WAITING_CONDUCTORS.clear();
        PoseManager.reset();
    }

}
