package org.ywzj.midi.client;

import net.minecraft.Util;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.ywzj.midi.network.message.CConduct;
import org.ywzj.midi.pose.PoseManager;

class ClientConductor {

    final LivingEntity player;
    private CConduct message;
    private long startedAt;
    private long lastFrame;
    private float yaw;
    private float pitch;
    private int lastStep = -1;

    ClientConductor(LivingEntity player, CConduct message) {
        this.player = player;
        this.yaw = player.getYHeadRot();
        this.pitch = player.getXRot();
        conduct(message);
        lastFrame = startedAt;
    }

    void conduct(CConduct message) {
        this.message = message;
        startedAt = Util.getMillis();
        lastStep = -1;
    }

    void update(long now) {
        turn(now);
        int step = (int) (message.phaseAfter(now - startedAt) * 24);
        if (step == lastStep) {
            return;
        }
        lastStep = step;
        var pose = new PoseManager.PlayPose();
        pose.leftArmRotX = -0.8f - message.velocity / 127f;
        float amplitude = 0.5f + 0.5f * message.velocity / 127f;
        // 第一拍上下挥动，第二拍横向收回。
        if (step < 24) {
            pose.rightArmRotX = -0.8f - Math.min(step, 24 - step) * 0.05f * amplitude;
            pose.rightArmRotZ = 0f;
        } else {
            pose.rightArmRotX = -0.9f;
            pose.rightArmRotY = Math.min(step - 24, 48 - step) * 0.03f * amplitude;
        }
        PoseManager.push(player.getUUID(), pose);
    }

    private void turn(long now) {
        long elapsed = Math.min(now - lastFrame, 100);
        lastFrame = now;
        if (message.leadId < 0 || !(player.level().getEntity(message.leadId) instanceof LivingEntity lead) || lead == player || !lead.isAlive()) {
            return;
        }
        var delta = lead.getEyePosition().subtract(player.getEyePosition());
        float targetYaw = (float) Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90;
        float targetPitch = (float) -Math.toDegrees(Math.atan2(delta.y, delta.horizontalDistance()));
        // 转头独立于挥拍帧率，沿较短的方向转动，身体稍后跟上。
        yaw = Mth.approachDegrees(yaw, targetYaw, 0.24f * elapsed);
        pitch = Mth.approachDegrees(pitch, targetPitch, 0.12f * elapsed);
        player.setYHeadRot(yaw);
        player.setYRot(yaw);
        player.setXRot(pitch);
        player.yBodyRot = Mth.approachDegrees(player.yBodyRot, yaw, 0.14f * elapsed);
    }

}
