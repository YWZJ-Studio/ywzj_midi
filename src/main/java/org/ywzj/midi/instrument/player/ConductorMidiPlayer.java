package org.ywzj.midi.instrument.player;

import net.minecraft.client.Minecraft;
import org.ywzj.midi.gui.screen.ConductorScreen;
import org.ywzj.midi.gui.waterfall.WaterfallPlayer;
import org.ywzj.midi.pose.action.ConductorPose;

public class ConductorMidiPlayer extends WaterfallPlayer {

    private final ConductorScreen conductorScreen;
    protected final ConductorPose conductorPose = new ConductorPose(Minecraft.getInstance().player);

    public ConductorMidiPlayer(ConductorScreen conductorScreen) {
        super(conductorScreen::refreshPlayback);
        this.conductorScreen = conductorScreen;
    }

    @Override
    public void handleStep() {
        super.handleStep();
        if (conductorScreen.needConductor) {
            updateConductorPose(conductorPose);
        } else {
            conductorPose.pause(true);
            conductorPose.setLookAtPlayer(null);
        }
    }

    @Override
    public void endCallback() {
        conductorPose.stop();
        super.endCallback();
    }

}
