package org.ywzj.midi.network.message;

import net.minecraft.network.FriendlyByteBuf;

public class CConduct {

    public final int entityId;
    public final int bpm;
    public final int velocity;
    public final int leadId;
    public final float phase;

    public CConduct(int entityId, int bpm, int velocity, int leadId, float phase) {
        this.entityId = entityId;
        this.bpm = bpm;
        this.velocity = velocity;
        this.leadId = leadId;
        this.phase = phase;
    }

    public static CConduct decode(FriendlyByteBuf buf) {
        return new CConduct(buf.readVarInt(), buf.readVarInt(), buf.readUnsignedByte(), buf.readVarInt() - 1, buf.readFloat());
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(entityId);
        buf.writeVarInt(bpm);
        buf.writeByte(velocity);
        buf.writeVarInt(leadId + 1);
        buf.writeFloat(phase);
    }

    // 两拍为一个完整的指挥动作，变速时从上一拍的位置接着走。
    public float phaseAfter(long elapsedMillis) {
        return (float) ((phase + elapsedMillis * (double) bpm / 60000) % 2);
    }

}
