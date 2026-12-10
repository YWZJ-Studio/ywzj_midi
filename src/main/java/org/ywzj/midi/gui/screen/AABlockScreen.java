package org.ywzj.midi.gui.screen;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.ywzj.midi.YwzjMidi;
import org.ywzj.midi.all.AllInstruments;
import org.ywzj.midi.blockentity.AABlockEntity;
import org.ywzj.midi.instrument.receiver.BlockMidiReceiver;

public class AABlockScreen extends MidiInstrumentScreen {

    private int note;
    private final AABlockEntity aaBlockEntity;

    public AABlockScreen(BlockPos pos, Component titleIn, AABlockEntity aaBlockEntity) {
        super(AllInstruments.fromId(YwzjMidi.modLocation("aa775")), new Vec3(pos.getX(), pos.getY(), pos.getZ()), titleIn);
        this.aaBlockEntity = aaBlockEntity;
        this.note = aaBlockEntity.note;
        this.receiver = new BlockMidiReceiver(aaBlockEntity);
    }

    @Override
    protected void bind() {
        super.bind();
        bindTuning(note, 0, 127, value -> note = value);
    }

    @Override
    public void onClose() {
        aaBlockEntity.note = note;
        aaBlockEntity.clientSendData(false);
        super.onClose();
    }

}
