package org.ywzj.midi.gui.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.ywzj.midi.audio.NotePlayer;
import org.ywzj.midi.instrument.Instrument;
import org.ywzj.midi.util.MidiUtils;

import java.util.UUID;

public class PluckedScreen extends PlayKeyScreen {

    public PluckedScreen(Instrument instrument, Vec3 pos, Component titleIn) {
        super(instrument, pos, titleIn);
    }

    @Override
    protected void playKey(String notation) {
        UUID uuid = UUID.randomUUID();
        int note = MidiUtils.notationToNote(notation);
        NotePlayer.playNote(uuid, Minecraft.getInstance().player.position(), instrument,
                variantId, note, velocity, 0, Minecraft.getInstance().player);
        releaseAfter(1000, () -> NotePlayer.stopNote(uuid, getMinecraft().player));
    }

}
