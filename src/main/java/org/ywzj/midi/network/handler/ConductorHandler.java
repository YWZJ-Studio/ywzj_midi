package org.ywzj.midi.network.handler;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.network.NetworkEvent;
import org.ywzj.midi.client.ClientPerformance;
import org.ywzj.midi.network.Channel;
import org.ywzj.midi.network.message.CConduct;
import org.ywzj.midi.network.message.SConduct;

import java.util.function.Supplier;

public class ConductorHandler {

    public static void send(LivingEntity conductor, CConduct message) {
        if (conductor.level().isClientSide) {
            Minecraft client = Minecraft.getInstance();
            client.execute(() -> {
                if (client.player == conductor) {
                    ClientPerformance.conduct(message);
                }
            });
            Channel.CHANNEL.sendToServer(message);
        } else if (conductor.getServer() != null) {
            conductor.getServer().execute(() -> PerformanceAudience.conduct(conductor, message, false));
        }
    }

    public static void onClientMessageReceived(CConduct message, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.setPacketHandled(true);
        ctx.enqueueWork(() -> {
            var sender = ctx.getSender();
            if (sender == null || sender.getId() != message.entityId) {
                return;
            }
            if (message.bpm < 0 || !Float.isFinite(message.phase) || message.phase < 0 || message.phase >= 2) {
                return;
            }
            PerformanceAudience.conduct(sender, message, true);
        });
    }

    public static void onServerMessageReceived(SConduct message, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.setPacketHandled(true);
        ctx.enqueueWork(() -> ClientPerformance.conduct(message));
    }

}
