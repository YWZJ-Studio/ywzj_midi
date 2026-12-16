package org.ywzj.midi.instrument.receiver;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.ywzj.midi.instrument.Instrument;

import javax.sound.midi.MidiMessage;
import javax.sound.midi.ShortMessage;

public class ViolMidiReceiver extends MidiReceiver {

    public ViolMidiReceiver(Instrument instrument, LivingEntity player, Vec3 pos) {
        super(instrument, player, pos);
    }

    @Override
    public void send(MidiMessage message, long timeStamp, int delay) {
        if (message instanceof ShortMessage note && note.getCommand() == ShortMessage.PROGRAM_CHANGE) {
            variantId = note.getData1() == 45 ? 1 : 0;
        } else {
            super.send(message, timeStamp, delay);
        }
    }

}
