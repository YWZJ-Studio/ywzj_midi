package org.ywzj.midi.gui.screen;

import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.ywzj.midi.all.AllInstruments;
import org.ywzj.midi.audio.NotePlayer;
import org.ywzj.midi.instrument.Instrument;
import org.ywzj.midi.util.MidiUtils;

import java.util.HashMap;
import java.util.UUID;

public abstract class PlaySustainScreen extends PlayKeyScreen {

    protected final HashMap<String, UUID> notes = new HashMap<>();

    protected PlaySustainScreen(Instrument instrument, Vec3 pos, Component title) {
        super(instrument, pos, title);
    }

    @Override
    protected void playKey(String notation) {
        UUID previous = notes.remove(notation);
        if (previous != null) {
            NotePlayer.stopNote(previous, getMinecraft().player);
            return;
        }
        UUID uuid = UUID.randomUUID();
        int note = MidiUtils.notationToNote(notation);
        var player = getMinecraft().player;
        NotePlayer.playNote(uuid, player.position(), instrument, variantId, note, velocity, 0, player,
                1, note, instrumentEntityId);
        if (instrument.getFamily() == AllInstruments.Family.STRING && !instrument.getVariant(variantId).isLoop()) {
            releaseAfter(1000, () -> NotePlayer.stopNote(uuid, player));
        } else {
            notes.put(notation, uuid);
        }
    }

    @Override
    protected boolean isSounding(String notation) {
        return notes.containsKey(notation);
    }

}
