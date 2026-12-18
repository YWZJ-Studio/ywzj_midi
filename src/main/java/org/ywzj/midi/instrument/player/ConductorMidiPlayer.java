package org.ywzj.midi.instrument.player;

import net.minecraft.client.Minecraft;
import org.ywzj.midi.gui.screen.ConductorScreen;
import org.ywzj.midi.gui.waterfall.WaterfallPlayer;
import org.ywzj.midi.pose.action.ConductorPose;

public class ConductorMidiPlayer extends WaterfallPlayer {

    private final ConductorScreen conductorScreen;

    public ConductorMidiPlayer(ConductorScreen conductorScreen) {
        super(conductorScreen::refreshPlayback);
        this.conductorScreen = conductorScreen;
        conductorPose = new ConductorPose(Minecraft.getInstance().player);
    }

    @Override
    protected boolean isConducting() {
        return conductorScreen.needConductor;
    }

    @Override
    public void endCallback() {
        conductorPose.stop();
        super.endCallback();
    }

}
