package org.ywzj.midi.item;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import org.ywzj.midi.client.render.item.InstrumentItemRenderer;

import java.util.function.Consumer;

public class InstrumentBlockItem extends BlockItem {

    public InstrumentBlockItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(InstrumentItemRenderer.EXTENSIONS);
    }

}
