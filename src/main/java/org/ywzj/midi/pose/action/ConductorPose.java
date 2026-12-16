package org.ywzj.midi.pose.action;

import net.minecraft.Util;
import net.minecraft.world.entity.LivingEntity;
import org.ywzj.midi.network.handler.ConductorHandler;
import org.ywzj.midi.network.message.CConduct;

public class ConductorPose {

    public final LivingEntity player;
    private CConduct current;
    private long updatedAt;

    public ConductorPose(LivingEntity player) {
        this.player = player;
    }

    public void update(int bpm, int velocity, LivingEntity lead) {
        int leadId = lead == null || lead == player ? -1 : lead.getId();
        if (current != null && current.bpm == bpm && current.velocity == velocity && current.leadId == leadId) {
            return;
        }
        long now = Util.getMillis();
        float phase = current == null ? 0 : current.phaseAfter(now - updatedAt);
        current = new CConduct(player.getId(), bpm, velocity, leadId, phase);
        updatedAt = now;
        ConductorHandler.send(player, current);
    }

    public void pause() {
        if (current != null && current.bpm > 0) {
            update(0, 0, null);
        }
    }

    public void stop() {
        pause();
        current = null;
    }

}
