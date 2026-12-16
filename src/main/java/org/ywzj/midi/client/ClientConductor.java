package org.ywzj.midi.client;

import net.minecraft.Util;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.world.entity.LivingEntity;
import org.ywzj.midi.network.message.CConduct;
import org.ywzj.midi.pose.PoseManager;

class ClientConductor {

    final LivingEntity player;
    private final CConduct message;
    private final long startedAt = Util.getMillis();
    private int lastStep = -1;

    ClientConductor(LivingEntity player, CConduct message) {
        this.player = player;
        this.message = message;
    }

    void update(long now) {
        int step = (int) (message.phaseAfter(now - startedAt) * 24);
        if (step == lastStep) {
            return;
        }
        lastStep = step;
        if (message.leadId >= 0 && player.level().getEntity(message.leadId) instanceof LivingEntity lead) {
            var eyes = EntityAnchorArgument.Anchor.EYES;
            player.lookAt(eyes, eyes.apply(lead));
        }
        var pose = new PoseManager.PlayPose();
        pose.leftArmRotX = -0.8f - message.velocity / 127f;
        // 第一拍上下挥动，第二拍横向收回。
        if (step < 24) {
            pose.rightArmRotX = -0.8f - Math.min(step, 24 - step) * 0.05f;
            pose.rightArmRotZ = 0f;
        } else {
            pose.rightArmRotX = -0.9f;
            pose.rightArmRotY = Math.min(step - 24, 48 - step) * 0.03f;
        }
        PoseManager.push(player.getUUID(), pose);
    }

}
