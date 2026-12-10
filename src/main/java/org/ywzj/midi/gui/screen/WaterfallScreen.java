package org.ywzj.midi.gui.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.ywzj.midi.gui.waterfall.WaterfallNote;
import org.ywzj.midi.gui.waterfall.WaterfallPlayer;

import java.util.List;

@OnlyIn(Dist.CLIENT)
public class WaterfallScreen extends ConcertScreen {

    private static final ResourceLocation KEYBOARD_TEX =
            new ResourceLocation("ywzj_midi", "textures/ui/keyboard.png");
    private static final int TEX_W = 1822;
    private static final int TEX_H = 154;

    private static final int KEYBOARD_WIDTH = 40;
    private static final int KEY_LINE_WIDTH = 2;

    private static final int MIN_NOTE = 12;
    private static final int MAX_NOTE = 108;
    private static final int KEY_COUNT = MAX_NOTE - MIN_NOTE + 1;

    private static final long LOOKAHEAD_TICKS = 1920; // 每四分音符 480 tick 时约为 4 拍

    private static final int[] CHANNEL_COLORS = {
            0xFF4A90D9,
            0xFF50B86C,
            0xFFE8843C,
            0xFF9B59B6,
            0xFFE74C8B,
            0xFF1ABC9C,
            0xFFF1C40F,
            0xFFE67E22,
            0xFF3498DB,
            0xFF2ECC71,
            0xFFE91E63,
            0xFF00BCD4,
            0xFFFF9800,
            0xFF8BC34A,
            0xFF795548,
            0xFF607D8B,
    };

    private final WaterfallPlayer waterfallPlayer;
    private final Screen parent;

    public WaterfallScreen(WaterfallPlayer waterfallPlayer, Screen parent, Component title) {
        super("waterfall", title);
        this.waterfallPlayer = waterfallPlayer;
        this.parent = parent;
    }

    @Override
    protected void bind() {
        el("close").setTextContent(Component.translatable("gui.back").getString());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (getLinkedDocument() == null) return;
        var rect = el("roll").getBoundingClientRect();
        double scale = getLinkedDocument().getViewport().renderScale();
        int top = (int) Math.ceil(rect.y * scale);

        int screenHeight = this.height - top;
        if (screenHeight <= 0) return;
        int screenWidth = this.width;
        float keyHeight = (float) screenHeight / KEY_COUNT;
        int waterfallLeft = KEYBOARD_WIDTH + KEY_LINE_WIDTH;
        int waterfallWidth = screenWidth - waterfallLeft;

        if (waterfallWidth <= 0) return;

        graphics.enableScissor(0, top, screenWidth, this.height);
        graphics.pose().pushPose();
        graphics.pose().translate(0, top, 200);
        graphics.fill(0, 0, screenWidth, screenHeight, 0xFF282727);
        float pxPerTick = waterfallWidth / (float) LOOKAHEAD_TICKS;
        long currentTick = waterfallPlayer.getCurrentTick();

        // 按实际经过时间推算 tick，使动画平滑。
        if (waterfallPlayer.isPlaying()) {
            double msPerTick = waterfallPlayer.getCurrentMsPerTick();
            if (msPerTick > 0) {
                long elapsed = System.currentTimeMillis() - waterfallPlayer.getLastStepTime();
                currentTick += (long) (elapsed / msPerTick);
            }
        }

        // 横线标出八度边界，竖线随 MIDI 时间向触发线移动。
        for (int row = 0; row < KEY_COUNT; row += 12) {
            int y = Math.round(row * keyHeight);
            if ((row / 12) % 2 == 0) {
                graphics.fill(waterfallLeft, y, screenWidth, Math.round((row + 12) * keyHeight), 0xFF302E2C);
            }
            graphics.fill(waterfallLeft, y, screenWidth, y + 1, 0xFF4A4540);
        }
        long interval = LOOKAHEAD_TICKS / 8;
        for (long offset = Math.floorMod(-currentTick, interval); offset < LOOKAHEAD_TICKS; offset += interval) {
            int x = waterfallLeft + Math.round(offset * pxPerTick);
            graphics.fill(x, 0, x + 1, screenHeight, 0xFF47423D);
        }

        long windowEnd = currentTick + LOOKAHEAD_TICKS;
        List<WaterfallNote> notes = waterfallPlayer.getWaterNotes();
        RenderSystem.enableBlend();

        for (WaterfallNote note : notes) {
            long start = note.startTick();
            long end = start + note.duration();

            if (end < currentTick) continue;
            if (start > windowEnd) continue;

            long visibleStart = Math.max(start, currentTick);
            long visibleEnd = Math.min(end, windowEnd);

            float noteX = waterfallLeft + (visibleStart - currentTick) * pxPerTick;
            float noteW = Math.max(1, (visibleEnd - visibleStart) * pxPerTick);

            int noteIdx = note.note() - MIN_NOTE;
            if (noteIdx < 0 || noteIdx >= KEY_COUNT) continue;

            float noteY = noteIdx * keyHeight;
            float noteH = Math.max(1, keyHeight);

            int color = CHANNEL_COLORS[note.channel() % CHANNEL_COLORS.length];
            int alpha = 0xC0;
            int r = (color >> 16) & 0xFF;
            int g = (color >> 8) & 0xFF;
            int b = color & 0xFF;

            if (currentTick >= start && currentTick < end) {
                r = Math.min(255, r + 40);
                g = Math.min(255, g + 40);
                b = Math.min(255, b + 40);
            }

            int fillColor = (alpha << 24) | (r << 16) | (g << 8) | b;
            graphics.fill((int) noteX, (int) noteY, (int) (noteX + noteW), (int) (noteY + noteH), fillColor);

            int borderColor = (0x80 << 24) | ((r / 2) << 16) | ((g / 2) << 8) | (b / 2);
            graphics.fill((int) noteX, (int) noteY, (int) (noteX + noteW), (int) noteY + 1, borderColor);
            graphics.fill((int) noteX, (int) (noteY + noteH) - 1, (int) (noteX + noteW), (int) (noteY + noteH), borderColor);
        }

        // 将完整键盘纹理旋转 90°，绘制到左侧。
        RenderSystem.setShaderTexture(0, KEYBOARD_TEX);
        graphics.pose().pushPose();
        graphics.pose().translate(KEYBOARD_WIDTH, 0, 0);
        graphics.pose().mulPose(Axis.ZP.rotationDegrees(90));
        float sx = (float) screenHeight / TEX_W;
        float sy = (float) KEYBOARD_WIDTH / TEX_H;
        graphics.pose().scale(sx, sy, 1);
        graphics.blit(KEYBOARD_TEX, 0, 0, 0, 0, TEX_W, TEX_H, TEX_W, TEX_H);
        graphics.pose().popPose();

        // 音符触发线
        graphics.fill(KEYBOARD_WIDTH, 0, KEYBOARD_WIDTH + KEY_LINE_WIDTH, screenHeight, 0xFFE0B58E);

        // 标注各八度的 C 音
        int textColor = 0xFF888888;
        for (int note = MIN_NOTE; note <= MAX_NOTE; note++) {
            if (note % 12 == 0) {
                int octave = note / 12 - 1;
                String label = "C" + octave;
                int noteIdx = note - MIN_NOTE;
                int labelY = (int) (noteIdx * keyHeight + keyHeight / 2 - 4);
                graphics.drawString(this.font, label, 4, labelY, textColor);
            }
        }

        String tickInfo = Component.translatable("ui.ywzj_midi.tick_position", currentTick).getString();
        graphics.drawString(this.font, tickInfo, waterfallLeft + 4, 4, 0xFFFFFFFF);

        graphics.flush();
        RenderSystem.disableBlend();

        graphics.pose().popPose();
        graphics.disableScissor();
    }

    @Override
    public void onClose() {
        super.onClose();
        if (this.minecraft != null) {
            this.minecraft.setScreen(parent);
        }
    }

}
