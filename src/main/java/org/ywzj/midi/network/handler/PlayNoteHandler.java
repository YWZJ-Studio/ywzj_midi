package org.ywzj.midi.network.handler;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.network.NetworkEvent;
import org.ywzj.midi.all.AllInstruments;
import org.ywzj.midi.audio.NotePlayer;
import org.ywzj.midi.client.ClientPerformance;
import org.ywzj.midi.network.message.CPlayNote;
import org.ywzj.midi.network.message.SPlayNote;

import java.util.function.Supplier;

public class PlayNoteHandler {

    public static void onClientMessageReceived(CPlayNote message, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.setPacketHandled(true);
        ctx.enqueueWork(() -> {
            if (ctx.getSender() != null && message.action != CPlayNote.Action.SYNC) {
                broadcastNote(ctx.getSender(), message, true);
            }
        });
    }

    public static void onServerMessageReceived(SPlayNote message, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.setPacketHandled(true);
        ctx.enqueueWork(() -> play(message));
    }

    public static void broadcastNote(LivingEntity sender, CPlayNote message, boolean fromClient) {
        var server = sender.getServer();
        if (server != null) {
            server.execute(() -> PerformanceAudience.note(sender, message, fromClient));
        }
    }

    @OnlyIn(Dist.CLIENT)
    public static void play(CPlayNote message) {
        if (message.hasNote()) {
            var instrument = AllInstruments.fromId(message.instrumentId);
            ClientPerformance.press(message, instrument);
            if (message.action != CPlayNote.Action.SYNC) {
                var uuid = message.action == CPlayNote.Action.HIT ? null : message.uuid;
                NotePlayer.playClientNote(uuid, new Vec3(message.x, message.y, message.z), instrument,
                        message.variantId, message.note, message.velocity, message.delay, message.performerCount);
            }
        } else {
            ClientPerformance.release(message.uuid);
            if (message.action == CPlayNote.Action.STOP) {
                NotePlayer.stopClientNote(message.uuid);
            }
        }
    }

}
