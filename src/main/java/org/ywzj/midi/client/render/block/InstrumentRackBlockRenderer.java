package org.ywzj.midi.client.render.block;

import com.github.mcmodderanchor.simplebedrockmodel.v1.client.renderer.BedrockModelRenderTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import org.ywzj.midi.YwzjMidi;
import org.ywzj.midi.block.InstrumentRackBlock;
import org.ywzj.midi.blockentity.InstrumentRackBlockEntity;
import org.ywzj.midi.client.resource.BaseInstrumentDisplay;
import org.ywzj.midi.client.resource.ClientAssetsManager;
import org.ywzj.midi.item.InstrumentItem;

import java.util.EnumSet;

public class InstrumentRackBlockRenderer implements BlockEntityRenderer<InstrumentRackBlockEntity> {

    private static final RenderType WOOD = RenderType.entityCutout(YwzjMidi.modLocation("textures/block/instrument_rack_block.png"));
    private static final ModelPart.Cube POST = cube(0, 0, -1, 0, -1, 2, 16, 2);
    private static final ModelPart.Cube FOOT = cube(0, 0, -1.6f, 0, -3, 3.2f, 1.8f, 11);
    private static final ModelPart.Cube CAP = cube(0, 32, -1.4f, 0, -1.4f, 2.8f, 1, 2.8f);
    private static final ModelPart.Cube BEAM = cube(0, 5, -8, -1.5f, -1, 16, 3, 2);
    private static final ModelPart.Cube TRIM = cube(0, 32, -8, 1.5f, -1.15f, 16, .45f, 2.3f);
    private static final ModelPart.Cube PLATE = cube(48, 48, -1.75f, -1.25f, 1, 3.5f, 2.5f, .4f);
    private static final ModelPart.Cube LINK = cube(48, 48, -.4f, -8, -.4f, .8f, 8, .8f);
    private static final ModelPart.Cube ARM = cube(48, 48, -.4f, -.4f, 0, .8f, .8f, 6);
    private static final ModelPart.Cube FORK = cube(48, 48, -1.7f, -.5f, -1.9f, 3.4f, .65f, .65f);
    private static final ModelPart.Cube GRIP = cube(35, 48, -.36f, -.5f, -1.3f, .72f, .75f, 3.15f);
    private static final ModelPart.Cube TIP = cube(48, 48, -.375f, -.5f, 1.8f, .75f, 1.6f, .75f);

    private static ModelPart.Cube cube(int u, int v, float x, float y, float z, float w, float h, float d) {
        return new ModelPart.Cube(u, v, x, y, z, w, h, d, 0, 0, 0, false, 64, 64, EnumSet.allOf(Direction.class));
    }

    public InstrumentRackBlockRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(InstrumentRackBlockEntity rack, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-rack.getBlockState().getValue(InstrumentRackBlock.FACING).toYRot()));
        pose.translate(InstrumentRackBlockEntity.firstColumn(rack.capacity()) + (rack.capacity() - 1) / 2.0, 0, 0);
        draw(rack, rack.capacity(), -1, null, pose, buffers, light, overlay);
        pose.popPose();
    }

    public static void draw(InstrumentRackBlockEntity rack, int count, int selected, int[] preview,
                            PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        float height = rack.hookHeight();
        var wood = buffers.getBuffer(WOOD);
        for (int side = -1; side <= 1; side += 2) {
            pose.pushPose();
            pose.translate(side * (count * .5 - .085), 0, -.21);
            FOOT.compile(pose.last(), wood, light, overlay, 1, 1, 1, 1);
            pose.pushPose();
            pose.scale(1, height + .17f, 1);
            POST.compile(pose.last(), wood, light, overlay, 1, 1, 1, 1);
            pose.popPose();
            pose.translate(0, height + .17, 0);
            CAP.compile(pose.last(), wood, light, overlay, 1, 1, 1, 1);
            pose.popPose();
        }
        for (int slot = 0; slot < count; slot++) {
            double x = slot - (count - 1) / 2.0;
            int[] values = slot == selected ? preview : rack.pose(slot);
            float dx = values[0] / 100f, dy = values[1] / 100f, dz = values[2] / 100f;
            pose.pushPose();
            pose.translate(x, height + .06, -.20);
            BEAM.compile(pose.last(), wood, light, overlay, 1, 1, 1, 1);
            TRIM.compile(pose.last(), wood, light, overlay, 1, 1, 1, 1);
            pose.translate(dx, 0, 0);
            PLATE.compile(pose.last(), wood, light, overlay, 1, 1, 1, 1);
            pose.translate(0, 0, .105);
            pose.pushPose();
            pose.translate(0, Math.max(0, dy - .06f), 0);
            pose.scale(1, Math.max(.02f, Math.abs(.06f - dy)) * 2, 1);
            LINK.compile(pose.last(), wood, light, overlay, 1, 1, 1, 1);
            pose.popPose();
            pose.translate(0, dy - .06, 0);
            pose.pushPose();
            pose.translate(0, 0, Math.min(0, .15f + dz));
            pose.scale(1, 1, Math.max(.02f, Math.abs(.15f + dz)) / .375f);
            ARM.compile(pose.last(), wood, light, overlay, 1, 1, 1, 1);
            pose.popPose();
            pose.translate(0, 0, .25 + dz);
            FORK.compile(pose.last(), wood, light, overlay, 1, 1, 1, 1);
            for (int side = -1; side <= 1; side += 2) {
                pose.pushPose();
                pose.translate(side * .08, 0, 0);
                GRIP.compile(pose.last(), wood, light, overlay, 1, 1, 1, 1);
                TIP.compile(pose.last(), wood, light, overlay, 1, 1, 1, 1);
                pose.popPose();
            }
            pose.popPose();
        }
        for (int slot = 0; slot < count; slot++) {
            var stack = rack.getInstrument(slot);
            if (stack.isEmpty()) {
                continue;
            }
            var instrument = InstrumentItem.resolveInstrument(stack);
            if (instrument == null) {
                continue;
            }
            var display = ClientAssetsManager.INSTANCE.getInstrumentDisplay(instrument.getInstrumentId()).orElse(null);
            if (display == null || display.getModel() == null || display.getTexture() == null) {
                continue;
            }
            int[] values = slot == selected ? preview : rack.pose(slot);
            pose.pushPose();
            pose.translate(slot - (count - 1) / 2.0 + values[0] / 100f, height + values[1] / 100f, .155 + values[2] / 100f);
            pose.mulPose(Axis.YP.rotationDegrees(values[4] / 100f));
            pose.mulPose(Axis.XP.rotationDegrees(values[3] / 100f));
            pose.mulPose(Axis.ZP.rotationDegrees(values[5] / 100f));
            var mount = display.getRackDisplay();
            if (mount != null) {
                BaseInstrumentDisplay.applyDisplay(pose, mount);
            } else {
                pose.translate(0, -.4, 0);
            }
            var hand = display.getDisplay(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND);
            if (hand != null) {
                var size = hand.scale();
                pose.scale(size.x, size.y, size.z);
            }
            var texture = display.getTexture();
            display.getModel().renderToBuffer(pose, buffers, RenderType.entityCutout(texture),
                    BedrockModelRenderTypes.polyMeshCutout(texture), light, overlay);
            pose.popPose();
        }
    }

}
