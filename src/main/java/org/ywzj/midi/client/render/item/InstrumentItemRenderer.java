package org.ywzj.midi.client.render.item;

import com.github.mcmodderanchor.simplebedrockmodel.v1.client.model.SlotModel;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.model.BedrockModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import org.ywzj.midi.YwzjMidi;
import org.ywzj.midi.client.resource.BaseInstrumentDisplay;
import org.ywzj.midi.client.resource.ClientAssetsManager;
import org.ywzj.midi.item.InstrumentBlockItem;
import org.ywzj.midi.item.InstrumentEntityItem;
import org.ywzj.midi.item.InstrumentItem;
import org.ywzj.midi.item.InstrumentToolItem;
import org.ywzj.midi.pose.handler.TromboneSlideHandler;

import javax.annotation.Nonnull;

public class InstrumentItemRenderer extends BlockEntityWithoutLevelRenderer {

    private static final SlotModel SLOT_MODEL = new SlotModel();
    public static final IClientItemExtensions EXTENSIONS = new IClientItemExtensions() {
        private InstrumentItemRenderer renderer;

        @Override
        public BlockEntityWithoutLevelRenderer getCustomRenderer() {
            if (renderer == null) {
                Minecraft mc = Minecraft.getInstance();
                renderer = new InstrumentItemRenderer(mc.getBlockEntityRenderDispatcher(), mc.getEntityModels());
            }
            return renderer;
        }
    };

    public InstrumentItemRenderer(BlockEntityRenderDispatcher pBlockEntityRenderDispatcher, EntityModelSet pEntityModelSet) {
        super(pBlockEntityRenderDispatcher, pEntityModelSet);
    }

    private static ResourceLocation getDisplayId(ItemStack itemStack) {
        if (itemStack.getItem() instanceof InstrumentBlockItem blockItem) {
            return BuiltInRegistries.BLOCK.getKey(blockItem.getBlock());
        }
        CompoundTag tag = itemStack.getTag();
        if (tag == null) {
            return null;
        }
        String displayIdStr;
        if (itemStack.getItem() instanceof InstrumentItem || itemStack.getItem() instanceof InstrumentEntityItem) {
            displayIdStr = tag.getString(InstrumentItem.TAG_INSTRUMENT_ID);
        } else if (itemStack.getItem() instanceof InstrumentToolItem) {
            displayIdStr = tag.getString(InstrumentToolItem.TAG_INSTRUMENT_TOOL_ID);
            if (!displayIdStr.isEmpty() && displayIdStr.indexOf(':') < 0) {
                displayIdStr = YwzjMidi.MOD_ID + ":" + displayIdStr;
            }
        } else {
            return null;
        }
        return displayIdStr.isEmpty() ? null : ResourceLocation.tryParse(displayIdStr);
    }

    @Override
    public void renderByItem(@Nonnull ItemStack itemStack, @Nonnull ItemDisplayContext transformType,
                             @Nonnull PoseStack poseStack, @Nonnull MultiBufferSource pBuffer,
                             int pPackedLight, int pPackedOverlay) {
        ResourceLocation displayId = getDisplayId(itemStack);
        if (displayId == null) {
            return;
        }
        BaseInstrumentDisplay display = ClientAssetsManager.INSTANCE.getInstrumentDisplay(displayId).orElse(null);
        if (display != null && display.hasCustomItemRenderer()) {
            poseStack.pushPose();
            {
                poseStack.translate(0.5, 0.5, 0.5);
                BaseInstrumentDisplay.Display itemDisplay = display.getDisplay(transformType);
                if (itemDisplay != null) {
                    BaseInstrumentDisplay.applyDisplay(poseStack, itemDisplay);
                }
                ResourceLocation slotTexture = display.getSlotTexture();
                BedrockModel model = display.getModel();
                ResourceLocation texture = display.getTexture();
                if (slotTexture != null) {
                    if (transformType != ItemDisplayContext.GUI) {
                        poseStack.mulPose(Axis.YN.rotationDegrees(-45f));
                    }
                    VertexConsumer buffer = pBuffer.getBuffer(RenderType.entityTranslucent(slotTexture));
                    SLOT_MODEL.renderToBuffer(poseStack, buffer, pPackedLight, pPackedOverlay, 1f, 1f, 1f, 1f);
                } else if (model != null && texture != null) {
                    VertexConsumer buffer = pBuffer.getBuffer(RenderType.entityCutout(texture));
                    var slide = TromboneSlideHandler.ID.equals(displayId) ? model.getBoneMap().get("slide") : null;
                    if (slide == null) {
                        model.renderToBuffer(poseStack, buffer, pPackedLight, pPackedOverlay, 1f, 1f, 1f, 1f);
                    } else {
                        float rest = slide.z;
                        try {
                            slide.z += TromboneSlideHandler.slideOffset(itemStack);
                            model.renderToBuffer(poseStack, buffer, pPackedLight, pPackedOverlay, 1f, 1f, 1f, 1f);
                        } finally {
                            slide.z = rest;
                        }
                    }
                }
            }
            poseStack.popPose();
        }
    }

}
