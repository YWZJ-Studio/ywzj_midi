package org.ywzj.midi.gui.screen;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.ywzj.midi.YwzjMidi;
import org.ywzj.midi.all.AllInstruments;
import org.ywzj.midi.blockentity.TimpaniBlockEntity;
import org.ywzj.midi.util.ComponentUtils;

public class TimpaniScreen extends MidiInstrumentScreen {

    private int note;
    private final TimpaniBlockEntity timpaniBlockEntity;

    public TimpaniScreen(BlockPos pos, TimpaniBlockEntity timpaniBlockEntity) {
        super(AllInstruments.fromId(YwzjMidi.modLocation("timpani")), new Vec3(pos.getX(), pos.getY(), pos.getZ()), ComponentUtils.translatable("ui.ywzj_midi.timpani"));
        this.timpaniBlockEntity = timpaniBlockEntity;
        this.note = timpaniBlockEntity.note;
    }

    @Override
    protected void bind() {
        super.bind();
        bindTuning(note, 36, 58, value -> note = value);
    }

    @Override
    public void onClose() {
        timpaniBlockEntity.note = note;
        timpaniBlockEntity.clientSendData(false);
        super.onClose();
    }

}
