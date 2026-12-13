package org.ywzj.midi.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import org.ywzj.midi.blockentity.NoteBlockEntity;

public class BedrockInstrumentBlock extends HorizontalBlock implements EntityBlock {

    public BedrockInstrumentBlock(Properties properties) {
        super(properties);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    public NoteBlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new NoteBlockEntity(pos, state);
    }

}
