package org.ywzj.midi.network.message;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraftforge.network.NetworkEvent;
import org.ywzj.midi.blockentity.InstrumentRackBlockEntity;

import java.util.function.Supplier;

public record CInstrumentRackUpdate(BlockPos pos, int capacity, int slot, int[] pose) {

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeByte(capacity);
        buf.writeByte(slot);
        for (int value : pose) buf.writeShort(value);
    }

    public static CInstrumentRackUpdate decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        int capacity = buf.readUnsignedByte();
        int slot = buf.readUnsignedByte();
        int[] pose = new int[InstrumentRackBlockEntity.AXES];
        for (int i = 0; i < pose.length; i++) pose[i] = buf.readShort();
        return new CInstrumentRackUpdate(pos, capacity, slot, pose);
    }

    public static void handle(CInstrumentRackUpdate update, Supplier<NetworkEvent.Context> supplier) {
        var context = supplier.get();
        context.enqueueWork(() -> {
            var player = context.getSender();
            if (player == null || !player.mayBuild() || player.isSpectator() || !update.pos.closerToCenterThan(player.position(), 8)) {
                return;
            }
            var level = player.serverLevel();
            if (!level.hasChunkAt(update.pos) || !level.mayInteract(player, update.pos) || !(level.getBlockEntity(update.pos) instanceof InstrumentRackBlockEntity rack)) {
                return;
            }
            if (!rack.configure(update.capacity, update.slot, update.pose)) {
                rack.sync();
                player.displayClientMessage(Component.translatable("ui.ywzj_midi.rack_space"), true);
            }
        });
        context.setPacketHandled(true);
    }

}
