package org.ywzj.midi.client.render.block;

import com.github.mcmodderanchor.simplebedrockmodel.v1.client.renderer.BedrockModelRenderTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.ywzj.midi.block.BedrockInstrumentBlock;
import org.ywzj.midi.client.resource.ClientAssetsManager;

public class BedrockInstrumentBlockRenderer<T extends BlockEntity> implements BlockEntityRenderer<T> {

    @Override
    public void render(T instrument, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        var state = instrument.getBlockState();
        if (!(state.getBlock() instanceof BedrockInstrumentBlock)) {
            return;
        }
        var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        var display = ClientAssetsManager.INSTANCE.getInstrumentDisplay(id).orElse(null);
        if (display == null || display.getModel() == null || display.getTexture() == null) {
            return;
        }

        var texture = display.getTexture();
        pose.pushPose();
        // 乐器包模型以方块中心为原点，默认朝北。
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(Direction.NORTH.toYRot() - state.getValue(BedrockInstrumentBlock.FACING).toYRot()));
        display.getModel().renderToBuffer(pose, buffers, RenderType.entityCutout(texture),
                BedrockModelRenderTypes.polyMeshCutout(texture), light, overlay);
        pose.popPose();
    }

}
