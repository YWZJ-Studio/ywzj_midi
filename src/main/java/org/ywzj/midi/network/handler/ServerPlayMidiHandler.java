package org.ywzj.midi.network.handler;

import net.minecraftforge.network.NetworkEvent;
import org.ywzj.midi.YwzjMidi;
import org.ywzj.midi.entity.FakePlayerEntity;
import org.ywzj.midi.instrument.player.ServerMidiPlayer;
import org.ywzj.midi.network.message.CPlayMidi;

import java.util.function.Supplier;

public class ServerPlayMidiHandler {

    public static void onServerMessageReceived(CPlayMidi message, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.setPacketHandled(true);
        ctx.enqueueWork(() -> {
            var sender = ctx.getSender();
            if (sender == null || !(sender.level().getEntity(message.conductorId) instanceof FakePlayerEntity conductor) || !conductor.isAlive() || sender.distanceToSqr(conductor) > 64 * 64) {
                return;
            }
            ServerMidiPlayer player = conductor.serverMidiPlayer;
            if (message.opCode == CPlayMidi.PLAY) {
                try {
                    new ServerMidiPlayer(sender, conductor).init(message);
                } catch (com.google.gson.JsonParseException exception) {
                    YwzjMidi.LOGGER.warn("Invalid concert playlist", exception);
                }
            } else if (player != null) {
                if (message.opCode == CPlayMidi.STOP) {
                    player.stopPlay();
                } else if (message.opCode == CPlayMidi.LOOP) {
                    player.toggleLoop();
                } else if (message.opCode == CPlayMidi.SEEK) {
                    player.seek(message.trackId, message.position, message.seekId);
                }
            }
        });
    }

}
