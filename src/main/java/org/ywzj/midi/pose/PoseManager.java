package org.ywzj.midi.pose;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import org.ywzj.midi.all.AllInstruments;
import org.ywzj.midi.instrument.Instrument;
import org.ywzj.midi.pose.handler.NotesHandler;
import org.ywzj.midi.pose.handler.TromboneSlideHandler;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

public class PoseManager {

    private final static HashMap<ResourceLocation, PlayPose> MAIN_HAND_HOLD_POSE = new HashMap<>();
    private final static HashMap<ResourceLocation, PlayPose> OFF_HAND_HOLD_POSE = new HashMap<>();
    private final static HashMap<UUID, PlayPose> POSE_CACHE = new HashMap<>();
    private final static HashMap<UUID, PlayPose> PENDING_POSES = new HashMap<>();
    private final static HashMap<ResourceLocation, List<NotesHandler>> POSE_NOTES_HANDLER = new HashMap<>();

    public static void registerHoldPose(Instrument instrument, InteractionHand interactionHand, PlayPose holdPose) {
        registerHoldPose(instrument == null ? null : instrument.getInstrumentId(), interactionHand, holdPose);
    }

    public static void registerHoldPose(ResourceLocation instrumentId, InteractionHand interactionHand, PlayPose holdPose) {
        if (instrumentId == null) {
            return;
        }
        if (interactionHand.equals(InteractionHand.MAIN_HAND)) {
            MAIN_HAND_HOLD_POSE.put(instrumentId, holdPose);
        } else if (interactionHand.equals(InteractionHand.OFF_HAND)) {
            OFF_HAND_HOLD_POSE.put(instrumentId, holdPose);
        }
    }

    public static PlayPose getHoldPose(Item instrumentItem, InteractionHand interactionHand) {
        Instrument instrument = AllInstruments.INSTRUMENTS_LOOKUP.get(instrumentItem);
        if (instrument != null) {
            if (interactionHand.equals(InteractionHand.MAIN_HAND)) {
                return MAIN_HAND_HOLD_POSE.get(instrument.getInstrumentId());
            } else if (interactionHand.equals(InteractionHand.OFF_HAND)) {
                return OFF_HAND_HOLD_POSE.get(instrument.getInstrumentId());
            }
        }
        return null;
    }

    public static void registerNotesHandler(NotesHandler notesHandler) {
        POSE_NOTES_HANDLER.computeIfAbsent(notesHandler.getInstrumentId(), k -> new ArrayList<>())
                .add(notesHandler);
    }

    public static void publish(LivingEntity player, PlayPose pose) {
        if (!player.level().isClientSide || pose == null) {
            return;
        }
        var level = player.level();
        UUID uuid = player.getUUID();
        Minecraft.getInstance().execute(() -> {
            if (Minecraft.getInstance().level == level) {
                push(uuid, pose);
            }
        });
    }

    public static void publish(LivingEntity player, PlayPose pose, Instrument instrument, List<Integer> notes) {
        pose.setNotes(instrument.getInstrumentId(), notes);
        publish(player, pose);
    }

    public static void push(UUID playerUuid, PlayPose pose) {
        POSE_CACHE.put(playerUuid, pose);
        PENDING_POSES.put(playerUuid, pose);
        if (pose.instrumentId == null || pose.notes == null || pose.notes.isEmpty()) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client.player != null && playerUuid.equals(client.player.getUUID()) && client.options.getCameraType().isFirstPerson()) {
            // 第一人称仍需更新手持长号的滑管，打击乐的转身动作不应转动玩家视角。
            if (TromboneSlideHandler.ID.equals(pose.instrumentId)) {
                TromboneSlideHandler.updateHeldSlide(client.player, pose.notes.get(0));
            }
            return;
        }
        for (NotesHandler handler : POSE_NOTES_HANDLER.getOrDefault(pose.instrumentId, List.of())) {
            handler.handle(playerUuid, pose.notes);
        }
    }

    // 保留联动模组的读取接口，动画按时间推进，只取最近一次更新。
    public static PlayPose poll(UUID playerUuid) {
        return PENDING_POSES.remove(playerUuid);
    }

    public static boolean notEmpty(UUID playerUuid) {
        return PENDING_POSES.containsKey(playerUuid);
    }

    public static PlayPose getCache(UUID playerUuid) {
        return POSE_CACHE.get(playerUuid);
    }

    public static void clearCache(LivingEntity player) {
        if (player.level().isClientSide) {
            Minecraft.getInstance().execute(() -> clearClientCache(player.getUUID()));
        }
    }

    public static void clearClientCache(UUID playerUuid) {
        POSE_CACHE.remove(playerUuid);
        PENDING_POSES.remove(playerUuid);
    }

    public static void reset() {
        POSE_CACHE.clear();
        PENDING_POSES.clear();
    }

    public static class PlayPose {

        public Float leftArmX;
        public Float leftArmY;
        public Float leftArmZ;
        public Float leftArmRotX;
        public Float leftArmRotY;
        public Float leftArmRotZ;
        public Float rightArmX;
        public Float rightArmY;
        public Float rightArmZ;
        public Float rightArmRotX;
        public Float rightArmRotY;
        public Float rightArmRotZ;
        public ResourceLocation instrumentId = null;
        public int instrumentEntityId = -1;
        public List<Integer> notes = new ArrayList<>();

        public PlayPose() {}

        public PlayPose(Float leftArmX, Float leftArmY, Float leftArmZ, Float leftArmRotX, Float leftArmRotY, Float leftArmRotZ, Float rightArmX, Float rightArmY, Float rightArmZ, Float rightArmRotX, Float rightArmRotY, Float rightArmRotZ) {
            setPose(leftArmX, leftArmY, leftArmZ, leftArmRotX, leftArmRotY, leftArmRotZ, rightArmX, rightArmY, rightArmZ, rightArmRotX, rightArmRotY, rightArmRotZ);
        }

        public PlayPose(PlayPose pose) {
            setPose(pose.leftArmX, pose.leftArmY, pose.leftArmZ, pose.leftArmRotX, pose.leftArmRotY, pose.leftArmRotZ, pose.rightArmX, pose.rightArmY, pose.rightArmZ, pose.rightArmRotX, pose.rightArmRotY, pose.rightArmRotZ);
            this.instrumentId = pose.instrumentId;
            this.notes = pose.notes == null ? new ArrayList<>() : new ArrayList<>(pose.notes);
            this.instrumentEntityId = pose.instrumentEntityId;
        }

        public void setNotes(ResourceLocation instrumentId, List<Integer> notes) {
            this.instrumentId = instrumentId;
            this.notes = notes;
        }

        public void setInstrumentEntityId(int instrumentEntityId) {
            this.instrumentEntityId = instrumentEntityId;
        }

        private void setPose(Float leftArmX, Float leftArmY, Float leftArmZ, Float leftArmRotX, Float leftArmRotY, Float leftArmRotZ, Float rightArmX, Float rightArmY, Float rightArmZ, Float rightArmRotX, Float rightArmRotY, Float rightArmRotZ) {
            this.leftArmX = leftArmX;
            this.leftArmY = leftArmY;
            this.leftArmZ = leftArmZ;
            this.leftArmRotX = leftArmRotX;
            this.leftArmRotY = leftArmRotY;
            this.leftArmRotZ = leftArmRotZ;
            this.rightArmX = rightArmX;
            this.rightArmY = rightArmY;
            this.rightArmZ = rightArmZ;
            this.rightArmRotX = rightArmRotX;
            this.rightArmRotY = rightArmRotY;
            this.rightArmRotZ = rightArmRotZ;
        }

    }

}
