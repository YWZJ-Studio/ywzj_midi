package org.ywzj.midi.network.message;

import net.minecraft.network.FriendlyByteBuf;

import java.nio.charset.StandardCharsets;

public class CPlayMidi {

    public static final short PLAY = 0;
    public static final short STOP = 1;
    public static final short LOOP = 2;
    public static final short SEEK = 3;

    public String midFileNames;
    public String configs;
    public int conductorId;
    public short opCode;
    public int trackId;
    public int position;
    public long seekId;

    public CPlayMidi() {}

    public CPlayMidi(String midFileNames, String configs, int conductorId, short opCode) {
        this.midFileNames = midFileNames;
        this.configs = configs;
        this.conductorId = conductorId;
        this.opCode = opCode;
    }

    public static CPlayMidi seek(int conductorId, int trackId, int position) {
        CPlayMidi data = new CPlayMidi("", "", conductorId, SEEK);
        data.trackId = trackId;
        data.position = position;
        data.seekId = System.nanoTime();
        return data;
    }

    public static CPlayMidi decode(FriendlyByteBuf buf) {
        CPlayMidi data = new CPlayMidi();
        byte[] bytes = new byte[buf.readInt()];
        buf.readBytes(bytes);
        data.midFileNames = new String(bytes, StandardCharsets.UTF_8);
        bytes = new byte[buf.readInt()];
        buf.readBytes(bytes);
        data.configs = new String(bytes, StandardCharsets.UTF_8);
        data.conductorId = buf.readInt();
        data.opCode = buf.readShort();
        if (data.opCode == SEEK) {
            data.trackId = buf.readInt();
            data.position = buf.readVarInt();
            if (buf.isReadable(Long.BYTES)) {
                data.seekId = buf.readLong();
            }
        }
        return data;
    }

    public void encode(FriendlyByteBuf buf) {
        byte[] bytes = midFileNames.getBytes(StandardCharsets.UTF_8);
        buf.writeInt(bytes.length);
        buf.writeBytes(bytes);
        bytes = configs.getBytes(StandardCharsets.UTF_8);
        buf.writeInt(bytes.length);
        buf.writeBytes(bytes);
        buf.writeInt(conductorId);
        buf.writeShort(opCode);
        if (opCode == SEEK) {
            buf.writeInt(trackId);
            buf.writeVarInt(position);
            buf.writeLong(seekId);
        }
    }

}
