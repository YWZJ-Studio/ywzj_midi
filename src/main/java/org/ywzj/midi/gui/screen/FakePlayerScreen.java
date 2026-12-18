package org.ywzj.midi.gui.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import org.ywzj.midi.entity.FakePlayerEntity;

public class FakePlayerScreen extends ConcertScreen {

    private final FakePlayerEntity musician;

    public FakePlayerScreen(Component title, FakePlayerEntity musician) {
        super("musician", title);
        this.musician = musician;
    }

    @Override
    protected void bind() {
        el("name").setValue(musician.getEntityData().get(FakePlayerEntity.NAME));
        el("name").setPlaceholder(FakePlayerEntity.DEFAULT_NAME);
        el("skin").setValue(musician.getEntityData().get(FakePlayerEntity.SKIN_URL));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (getLinkedDocument() == null) {
            return;
        }
        var rect = el("portrait").getBoundingClientRect();
        double scale = getLinkedDocument().getViewport().renderScale();
        int x = (int) ((rect.x + rect.width * 0.5) * scale);
        int y = (int) ((rect.y + rect.height * 0.87) * scale);
        int size = (int) (Math.min(rect.width * 0.36, rect.height * 0.36) * scale);
        if (size > 0) {
            InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, x, y, size, x - mouseX, y - size * 1.6f - mouseY, musician);
        }
    }

    @Override
    public void onClose() {
        if (getLinkedDocument() != null) {
            String name = el("name").getValue();
            musician.getEntityData().set(FakePlayerEntity.NAME, name.isEmpty() ? FakePlayerEntity.DEFAULT_NAME : name);
            musician.getEntityData().set(FakePlayerEntity.SKIN_URL, el("skin").getValue());
            musician.updateClientToServer();
        }
        super.onClose();
    }

}
