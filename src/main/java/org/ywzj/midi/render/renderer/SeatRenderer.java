package org.ywzj.midi.render.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.ywzj.midi.all.AllItems;
import org.ywzj.midi.entity.SeatEntity;

public class SeatRenderer extends EntityRenderer<SeatEntity> {

    private static final ItemStack BENCH = new ItemStack(AllItems.PIANO_BENCH.get());
    private static final ItemStack CHAIR = new ItemStack(AllItems.ORCHESTRA_CHAIR.get());
    private final ItemRenderer itemRenderer;

    public SeatRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(SeatEntity entity, float yaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffer, int light) {
        renderSeat(itemRenderer, entity.level(), entity.isBench(), entity.getViewYRot(partialTicks), poseStack, buffer, light);
        super.render(entity, yaw, partialTicks, poseStack, buffer, light);
    }

    static void renderSeat(ItemRenderer renderer, Level level, boolean bench, float yaw,
                           PoseStack poseStack, MultiBufferSource buffer, int light) {
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
        // 物品渲染以 (8, 8, 8) 为中心，琴凳模型中心在 X = 16，需沿 X 轴负方向平移半格。
        poseStack.translate(bench ? -0.5 : 0, 0.5, 0);
        renderer.renderStatic(bench ? BENCH : CHAIR, ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY,
                poseStack, buffer, level, 0);
        poseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(SeatEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }

}
