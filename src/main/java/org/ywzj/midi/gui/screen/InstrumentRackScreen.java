package org.ywzj.midi.gui.screen;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.math.Axis;
import com.sighs.apricityui.init.Element;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.ywzj.midi.block.InstrumentRackBlock;
import org.ywzj.midi.blockentity.InstrumentRackBlockEntity;
import org.ywzj.midi.client.render.block.InstrumentRackBlockRenderer;
import org.ywzj.midi.network.Channel;
import org.ywzj.midi.network.message.CInstrumentRackUpdate;

import java.util.Arrays;
import java.util.Locale;

import static org.ywzj.midi.blockentity.InstrumentRackBlockEntity.*;

public class InstrumentRackScreen extends ConcertScreen {

    private final InstrumentRackBlockEntity rack;
    private int count;
    private int slot;
    private int[] values;
    private boolean dirty;
    private boolean orbit;
    private int dragging = -1;
    private float pitch = 12, yaw = -18, zoom = 1;

    public InstrumentRackScreen(InstrumentRackBlockEntity rack, int slot) {
        super("instrument_rack", Component.translatable("block.ywzj_midi.instrument_rack_block"));
        this.rack = rack;
        this.count = rack.capacity();
        this.slot = slot;
        this.values = rack.pose(slot).clone();
        setPauseGame(false);
        setShowDefaultBackground(false);
    }

    @Override
    protected void bind() {
        click("minus", () -> resizeRack(count - 1));
        click("plus", () -> resizeRack(count + 1));
        click("reset", () -> {
            Arrays.fill(values, 0);
            dirty = true;
            refresh();
            submit();
        });
        click("view", () -> {
            pitch = 12;
            yaw = -18;
            zoom = 1;
        });
        for (int i = 0; i < MAX_SLOTS; i++) {
            int index = i;
            click("slot" + i, () -> select(index));
        }
        for (int i = 0; i < AXES; i++) {
            int axis = i;
            Element range = el("axis" + i);
            Element field = el("value" + i);
            range.addEventListener("input", e -> update(axis, range, field));
            field.addEventListener("input", e -> update(axis, field, range));
            range.addEventListener("change", e -> submit());
            field.addEventListener("change", e -> {
                update(axis, field, range);
                field.setValue(format(axis));
                submit();
            });
        }
        refresh();
    }

    private String format(int axis) {
        return String.format(Locale.ROOT, "%.2f", values[axis] / 100.0);
    }

    private void update(int axis, Element source, Element partner) {
        try {
            float value = Float.parseFloat(source.getValue());
            if (!Float.isFinite(value)) {
                return;
            }
            values[axis] = Mth.clamp(Math.round(value * 100), -limit(axis), limit(axis));
            partner.setValue(format(axis));
            dirty = true;
        } catch (NumberFormatException ignored) {
            // 用户可能只输入了负号或小数点，等数字输完整后再更新。
        }
    }

    private void resizeRack(int size) {
        if (size < 1 || size > MAX_SLOTS) {
            return;
        }
        if (!rack.canResize(size) || !InstrumentRackBlock.hasRoom(rack, size)) {
            el("warning").setTextContent(ui(rack.canResize(size) ? "rack_space" : "rack_occupied"));
            return;
        }
        if (slot >= size) {
            select(size - 1);
        }
        count = size;
        dirty = true;
        refresh();
        submit();
    }

    private void select(int index) {
        if (index >= count || index == slot) {
            return;
        }
        submit();
        slot = index;
        values = rack.pose(slot).clone();
        refresh();
    }

    private void refresh() {
        el("warning").setTextContent("");
        el("count").setTextContent(count + " / " + MAX_SLOTS);
        el("minus").setDisabled(count == 1);
        el("plus").setDisabled(count == MAX_SLOTS);
        for (int i = 0; i < MAX_SLOTS; i++) {
            Element button = el("slot" + i);
            button.setDisabled(i >= count);
            button.getClassList().toggle("selected", i == slot);
        }
        var item = rack.getInstrument(slot);
        el("name").setTextContent(item.isEmpty() ? ui("rack_empty") : item.getHoverName().getString());
        for (int i = 0; i < AXES; i++) {
            el("axis" + i).setValue(format(i));
            el("value" + i).setValue(format(i));
        }
    }

    private void submit() {
        if (!dirty || rack.isRemoved()) {
            return;
        }
        dirty = false;
        Channel.CHANNEL.sendToServer(new CInstrumentRackUpdate(rack.getBlockPos(), count, slot, values.clone()));
    }

    @Override
    public void removed() {
        submit();
        super.removed();
    }

    @Override
    public void tick() {
        super.tick();
        if (rack.isRemoved() || minecraft.player == null || !rack.getBlockPos().closerToCenterThan(minecraft.player.position(), 8)) {
            onClose();
        }
    }

    private record Bounds(double x, double y, double width, double height) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + width && my >= y && my < y + height;
        }
    }

    private Bounds bounds() {
        return bounds("preview");
    }

    private Bounds bounds(String id) {
        var doc = getLinkedDocument();
        if (doc == null || doc.getLayout().needsInitialFullCommit()) {
            return new Bounds(0, 0, 0, 0);
        }
        var rect = el(id).getBoundingClientRect();
        double scale = doc.getViewport().renderScale();
        return new Bounds(rect.x * scale, rect.y * scale, rect.width * scale, rect.height * scale);
    }

    private void dragAxis(double x) {
        var track = bounds("axis" + dragging);
        double ratio = Mth.clamp((x - track.x) / track.width, 0, 1);
        values[dragging] = (int) Math.round((2 * ratio - 1) * limit(dragging));
        el("axis" + dragging).setValue(format(dragging));
        el("value" + dragging).setValue(format(dragging));
        dirty = true;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button == 0 && y > bounds().y - 10) {
            for (int i = 0; i < AXES; i++) {
                if (bounds("axis" + i).contains(x, y)) {
                    dragging = i;
                    dragAxis(x);
                    return true;
                }
            }
        }
        orbit = button == 0 && bounds().contains(x, y);
        return orbit || super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (dragging >= 0) {
            dragAxis(x);
            return true;
        }
        if (!orbit) {
            return super.mouseDragged(x, y, button, dx, dy);
        }
        yaw += (float) dx;
        pitch = Mth.clamp(pitch + (float) dy, -80, 80);
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (dragging >= 0) {
            dragAxis(x);
            dragging = -1;
            submit();
        }
        orbit = false;
        boolean result = super.mouseReleased(x, y, button);
        if (!editingField()) {
            submit();
        }
        return result;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double delta) {
        if (!bounds().contains(x, y)) {
            return super.mouseScrolled(x, y, delta);
        }
        zoom = Mth.clamp(zoom * (float) Math.pow(1.1, delta), .4f, 4);
        return true;
    }

    @Override
    public void render(GuiGraphics graphics, int x, int y, float partial) {
        super.render(graphics, x, y, partial);
        Bounds b = bounds();
        if (b.width <= 0 || b.height <= 0) {
            return;
        }
        float h = rack.hookHeight() + .32f;
        float scale = (float) Math.min(b.width / (count + .45), b.height / (h + .4)) * zoom * .90f;
        var pose = graphics.pose();
        graphics.flush();
        graphics.enableScissor((int) b.x, (int) b.y, (int) Math.ceil(b.x + b.width), (int) Math.ceil(b.y + b.height));
        pose.pushPose();
        try {
            Lighting.setupForEntityInInventory();
            pose.translate(b.x + b.width / 2, b.y + b.height / 2, 512);
            pose.scale(scale, -scale, scale);
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            pose.translate(0, -h / 2, 0);
            InstrumentRackBlockRenderer.draw(rack, count, slot, values, pose, graphics.bufferSource(), 15728880, OverlayTexture.NO_OVERLAY);
            graphics.flush();
        } finally {
            Lighting.setupFor3DItems();
            pose.popPose();
            graphics.disableScissor();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

}
