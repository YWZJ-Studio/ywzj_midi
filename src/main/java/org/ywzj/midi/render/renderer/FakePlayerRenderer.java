package org.ywzj.midi.render.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import org.ywzj.midi.all.AllBlocks;
import org.ywzj.midi.block.HorizontalBlock;
import org.ywzj.midi.entity.FakePlayerEntity;
import org.ywzj.midi.render.model.FakePlayerModel;
import org.ywzj.midi.storage.FakePlayerSkin;

import java.util.regex.Pattern;

public class FakePlayerRenderer extends LivingEntityRenderer<FakePlayerEntity, FakePlayerModel> {

    private static final Pattern PIANIST = Pattern.compile("(?:piano|pianist|钢琴|钢琴家)(?:[_ -]?[0-9]+)?", Pattern.CASE_INSENSITIVE);
    private static final float CHAIR_HEIGHT = 9F / 16F;
    private static final float BENCH_HEIGHT = 9.5F / 16F;
    // 髋关节旋转中心位于模型高度 12 像素处，坐下时大腿下缘比它低约 2.75 像素。
    private static final float THIGH_HEIGHT = (12F - 2.75F) / 16F;
    private final BlockRenderDispatcher blockRenderer;

    public FakePlayerRenderer(EntityRendererProvider.Context context) {
        super(context, new FakePlayerModel(context.bakeLayer(ModelLayers.PLAYER)), 0.5f);
        this.blockRenderer = context.getBlockRenderDispatcher();
        this.addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
        this.addLayer(new HumanoidArmorLayer<>(this, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)), new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),context.getModelManager()));
        this.addLayer(new CustomHeadLayer<>(this, context.getModelSet(), context.getItemInHandRenderer()));
    }

    @Override
    public void render(FakePlayerEntity entity, float yaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffer, int light) {
        poseStack.pushPose();
        float scale = entity.isBaby() ? 0.5F : 0.9375F;
        if (entity.isSitting() && !entity.isPassenger()) {
            double seatHeight = renderSeat(entity, partialTicks, poseStack, buffer, light);
            poseStack.translate(0, seatHeight - THIGH_HEIGHT * scale, 0);
        }
        poseStack.scale(scale, scale, scale);
        super.render(entity, yaw, partialTicks, poseStack, buffer, light);
        poseStack.popPose();
    }

    private double renderSeat(FakePlayerEntity entity, float partialTicks, PoseStack poseStack, MultiBufferSource buffer, int light) {
        BlockState placed = entity.getBlockStateOn();
        if (placed.is(AllBlocks.ORCHESTRA_CHAIR_BLOCK.get()) || placed.is(AllBlocks.PIANO_BENCH_BLOCK.get())) {
            return 0;
        }

        boolean piano = PIANIST.matcher(entity.getEntityData().get(FakePlayerEntity.NAME)).matches();
        BlockState seat = (piano ? AllBlocks.PIANO_BENCH_BLOCK : AllBlocks.ORCHESTRA_CHAIR_BLOCK)
                .get().defaultBlockState().setValue(HorizontalBlock.FACING, Direction.NORTH);
        float bodyYaw = Mth.rotLerp(partialTicks, entity.yBodyRotO, entity.yBodyRot);
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(-bodyYaw));
        // 方块朝北时，座椅模型面向 +Z。乐团椅的座面中心在 (8, 8)，琴凳的在 (16, 8)。
        poseStack.translate(piano ? -1.0 : -0.5, 0, -0.5);
        blockRenderer.renderSingleBlock(seat, poseStack, buffer, light, OverlayTexture.NO_OVERLAY);
        poseStack.popPose();
        return piano ? BENCH_HEIGHT : CHAIR_HEIGHT;
    }

    @Override
    protected boolean shouldShowName(FakePlayerEntity entity) {
        return true;
    }

    @Override
    public ResourceLocation getTextureLocation(FakePlayerEntity fakePlayerEntity) {
        ResourceLocation location = FakePlayerSkin.SKINS.get(fakePlayerEntity.getEntityData().get(FakePlayerEntity.NAME));
        return location == null ? Minecraft.getInstance().player.getSkinTextureLocation() : location;
    }

}
