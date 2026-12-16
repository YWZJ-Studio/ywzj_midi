package org.ywzj.midi.network.message;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public class CPlayNote {

    public enum Action {
        PRESS, RELEASE, STOP, HIT, SYNC
    }

    public Action action;
    public UUID uuid;
    public int performerId;
    public int instrumentEntityId = -1;
    public int performerCount = 1;
    public double x;
    public double y;
    public double z;
    public ResourceLocation instrumentId;
    public int variantId;
    public int key;
    public int note;
    public int velocity;
    public int delay;

    public CPlayNote() {}

    public CPlayNote(UUID uuid) {
        this(uuid, Action.STOP);
    }

    public CPlayNote(UUID uuid, Action action) {
        this.uuid = uuid;
        this.action = action;
    }

    public CPlayNote(Vec3 pos, ResourceLocation instrumentId, int variantId, int note, int velocity, int delay, UUID uuid) {
        this(uuid, Action.PRESS);
        this.x = pos.x;
        this.y = pos.y;
        this.z = pos.z;
        this.instrumentId = instrumentId;
        this.variantId = variantId;
        this.key = note;
        this.note = note;
        this.velocity = velocity;
        this.delay = delay;
    }

    public boolean hasNote() {
        return action == Action.PRESS || action == Action.HIT || action == Action.SYNC;
    }

    public static CPlayNote decode(FriendlyByteBuf buf) {
        CPlayNote data = new CPlayNote(buf.readUUID(), buf.readEnum(Action.class));
        if (!data.hasNote()) {
            return data;
        }
        data.performerId = buf.readVarInt();
        data.instrumentEntityId = buf.readVarInt() - 1;
        data.performerCount = Math.max(1, buf.readVarInt());
        data.x = buf.readDouble();
        data.y = buf.readDouble();
        data.z = buf.readDouble();
        data.instrumentId = buf.readResourceLocation();
        data.variantId = buf.readVarInt();
        data.key = buf.readVarInt();
        data.note = buf.readVarInt();
        data.velocity = buf.readVarInt();
        data.delay = buf.readVarInt();
        return data;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(uuid);
        buf.writeEnum(action);
        // 踩下延音踏板时先松键，抬起踏板才停音，两次都沿用起音时的编号。
        if (!hasNote()) {
            return;
        }
        buf.writeVarInt(performerId);
        buf.writeVarInt(instrumentEntityId + 1);
        buf.writeVarInt(performerCount);
        buf.writeDouble(x);
        buf.writeDouble(y);
        buf.writeDouble(z);
        buf.writeResourceLocation(instrumentId);
        buf.writeVarInt(variantId);
        buf.writeVarInt(key);
        buf.writeVarInt(note);
        buf.writeVarInt(velocity);
        buf.writeVarInt(delay);
    }

}
