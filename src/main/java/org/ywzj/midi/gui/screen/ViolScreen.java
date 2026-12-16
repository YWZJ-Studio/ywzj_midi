package org.ywzj.midi.gui.screen;

import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.ywzj.midi.instrument.Instrument;

public class ViolScreen extends PlaySustainScreen {

    public ViolScreen(Instrument instrument, Vec3 pos, Component titleIn) {
        super(instrument, pos, titleIn);
    }

}
