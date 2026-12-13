package org.ywzj.midi.gui.screen;

import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.ywzj.midi.instrument.Instrument;

import java.util.HashMap;
import java.util.UUID;

public abstract class PlaySustainScreen extends PlayKeyScreen {

    protected final HashMap<String, UUID> notes = new HashMap<>();

    protected PlaySustainScreen(Instrument instrument, Vec3 pos, Component title) {
        super(instrument, pos, title);
    }

    @Override
    protected boolean isSounding(String notation) {
        return notes.containsKey(notation);
    }

}
