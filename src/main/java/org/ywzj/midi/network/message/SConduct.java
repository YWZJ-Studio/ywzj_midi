package org.ywzj.midi.network.message;

import net.minecraft.network.FriendlyByteBuf;

public class SConduct extends CConduct {

    public SConduct(CConduct message, long elapsedMillis) {
        super(message.entityId, message.bpm, message.velocity, message.leadId, message.phaseAfter(elapsedMillis));
    }

    public static SConduct decode(FriendlyByteBuf buf) {
        return new SConduct(CConduct.decode(buf), 0);
    }

}
