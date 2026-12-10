package org.ywzj.midi.gui.screen;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.ywzj.midi.audio.NotePlayer;
import org.ywzj.midi.instrument.Instrument;
import org.ywzj.midi.instrument.receiver.PercussionMidiReceiver;
import org.ywzj.midi.pose.PoseManager;
import org.ywzj.midi.script.MidiPoseScriptContext;
import org.ywzj.midi.script.MidiScriptPoseProvider;
import org.ywzj.midi.util.MidiUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.UUID;

public class ClavichordScreen extends PlayKeyScreen {

    private boolean uiPedal = false;

    public ClavichordScreen(Instrument instrument, BlockPos pos, Component titleIn) {
        super(instrument, new Vec3(pos.getX(), pos.getY(), pos.getZ()), titleIn);
    }

    @Override
    protected void bind() {
        super.bind();
        show("pedal", true);
        el("pedal").setTextContent(ui(uiPedal ? "pedal_on" : "pedal_off"));
        el("pedal").getClassList().toggle("selected", uiPedal);
        click("pedal", () -> {
            uiPedal = !uiPedal;
            el("pedal").getClassList().toggle("selected", uiPedal);
            el("pedal").setTextContent(ui(uiPedal ? "pedal_on" : "pedal_off"));
        });
    }

    @Override
    protected void playKey(String notation) {
        UUID uiNoteUuid = UUID.randomUUID();
        int note = MidiUtils.notationToNote(notation);
        if (receiver instanceof PercussionMidiReceiver percussionReceiver) {
            percussionReceiver.publishStrikeFrames(note, velocity);
            NotePlayer.playNote(uiNoteUuid, pos, instrument, variantId, note, velocity, 0, getMinecraft().player);
        } else {
            receiver.playNote(variantId, note, velocity, 0);
            MidiPoseScriptContext ctx = new MidiPoseScriptContext();
            ctx.setInstrumentId(instrument.getInstrumentId());
            ctx.setNotes(Collections.singletonList(note));
            PoseManager.PlayPose pose = MidiScriptPoseProvider.getInstance().computePlayPose(instrument, ctx);
            if (pose != null) {
                publishPose(pose, instrument, new ArrayList<>(receiver.getPlayedNotes()));
            }
        }
        releaseAfter(uiPedal ? 10000 : 800, () -> {
            if (receiver instanceof PercussionMidiReceiver) {
                NotePlayer.stopNote(uiNoteUuid, getMinecraft().player);
            } else {
                receiver.stopNote(note);
                publishPose(new PoseManager.PlayPose(), instrument, new ArrayList<>(receiver.getPlayedNotes()));
            }
        });
    }

}
