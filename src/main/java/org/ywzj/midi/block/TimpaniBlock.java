package org.ywzj.midi.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.ywzj.midi.YwzjMidi;
import org.ywzj.midi.all.AllInstruments;
import org.ywzj.midi.audio.NotePlayer;
import org.ywzj.midi.blockentity.TimpaniBlockEntity;
import org.ywzj.midi.gui.ScreenManager;
import org.ywzj.midi.item.InstrumentToolItem;
import org.ywzj.midi.pose.action.TimpaniPlayPose;

import java.util.UUID;

public class TimpaniBlock extends BedrockInstrumentBlock {

    private static final VoxelShape SHAPE_NORTH = Shapes.box(0, 0.01, -0.2, 1, 0.95, 0.85);
    private static final VoxelShape SHAPE_SOUTH = Shapes.box(0, 0.01, 0.15, 1, 0.95, 1.2);
    private static final VoxelShape SHAPE_EAST = Shapes.box(0.15, 0.01, 0, 1.2, 0.95, 1);
    private static final VoxelShape SHAPE_WEST = Shapes.box(-0.2, 0.01, 0, 0.85, 0.95, 1);

    public TimpaniBlock(Properties properties) {
        super(properties);
    }

    @Override
    public TimpaniBlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TimpaniBlockEntity(pos, state);
    }

    @Override
    public InteractionResult use(BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand, BlockHitResult ray) {
        if (!world.isClientSide || hand != InteractionHand.MAIN_HAND
                || !(world.getBlockEntity(pos) instanceof TimpaniBlockEntity timpani)) {
            return InteractionResult.PASS;
        }
        if (player.isCrouching()) {
            ScreenManager.openTimpaniScreen(pos, timpani);
        } else {
            var instrument = AllInstruments.fromId(YwzjMidi.modLocation("timpani"));
            if (InstrumentToolItem.matches(player.getItemInHand(hand), instrument)) {
                if (timpani.timpaniPlayPose == null) {
                    timpani.timpaniPlayPose = new TimpaniPlayPose(player);
                }
                timpani.timpaniPlayPose.hit(timpani.note);
                NotePlayer.playNote(UUID.randomUUID(), new Vec3(pos.getX(), pos.getY(), pos.getZ()), instrument,
                        0, timpani.note, 127, 0, player);
            }
        }
        return InteractionResult.PASS;
    }

    @Override
    public VoxelShape getShape(BlockState pState, BlockGetter pLevel, BlockPos pPos, CollisionContext pContext) {
        return switch (pState.getValue(FACING)) {
            case NORTH -> SHAPE_NORTH;
            case SOUTH -> SHAPE_SOUTH;
            case EAST -> SHAPE_EAST;
            case WEST -> SHAPE_WEST;
            case DOWN, UP -> null;
        };
    }

}
