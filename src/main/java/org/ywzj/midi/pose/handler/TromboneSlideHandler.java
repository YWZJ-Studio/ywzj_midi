package org.ywzj.midi.pose.handler;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.ywzj.midi.YwzjMidi;
import org.ywzj.midi.item.InstrumentItem;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

public class TromboneSlideHandler extends NotesHandler {

    public static final ResourceLocation ID = YwzjMidi.modLocation("trombone");
    private static final float[] SLIDE_OFFSETS = {-6.125f, -5.375f, -4.55f, -3.625f, -1.85f, -0.975f, 0};
    private static final Map<ItemStack, Integer> positions = new WeakHashMap<>();

    @Override
    public ResourceLocation getInstrumentId() {
        return ID;
    }

    @Override
    public void handle(UUID playerUuid, List<Integer> notes) {
        var level = Minecraft.getInstance().level;
        if (level == null || notes.isEmpty()) {
            return;
        }
        var player = level.getPlayerByUUID(playerUuid);
        if (player != null) {
            updateHeldSlide(player, notes.get(0));
            return;
        }
        for (var entity : level.entitiesForRendering()) {
            if (entity instanceof LivingEntity performer && performer.getUUID().equals(playerUuid)) {
                updateHeldSlide(performer, notes.get(0));
                return;
            }
        }
    }

    public static void updateHeldSlide(LivingEntity performer, int note) {
        for (ItemStack stack : performer.getHandSlots()) {
            if (stack.getItem() instanceof InstrumentItem && stack.hasTag()
                    && ID.toString().equals(stack.getTag().getString(InstrumentItem.TAG_INSTRUMENT_ID))) {
                positions.put(stack, noteToSlide(note));
            }
        }
    }

    public static float slideOffset(ItemStack stack) {
        return SLIDE_OFFSETS[positions.getOrDefault(stack, 6)];
    }

    public static Integer noteToSlide(Integer note) {
        return switch (note % 12) {
            case 0, 1 -> 6;
            case 2, 3 -> 5;
            case 4, 5 -> 4;
            case 6, 7 -> 3;
            case 8, 9 -> 2;
            case 10 -> 1;
            default -> 0;
        };
    }

}
