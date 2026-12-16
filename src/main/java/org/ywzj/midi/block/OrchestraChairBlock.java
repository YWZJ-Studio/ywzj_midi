package org.ywzj.midi.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3d;
import org.ywzj.midi.entity.SeatEntity;

public class OrchestraChairBlock extends HorizontalBlock {

    private static final VoxelShape SEAT = box(3, 0, 2.25, 13, 9, 13.75);
    private static final VoxelShape NORTH = Shapes.or(SEAT, box(3.5, 9, 0.75, 12.5, 16, 4.75));
    private static final VoxelShape SOUTH = Shapes.or(SEAT, box(3.5, 9, 11.25, 12.5, 16, 15.25));
    private static final VoxelShape EAST = Shapes.or(box(2.25, 0, 3, 13.75, 9, 13), box(11.25, 9, 3.5, 15.25, 16, 12.5));
    private static final VoxelShape WEST = Shapes.or(box(2.25, 0, 3, 13.75, 9, 13), box(0.75, 9, 3.5, 4.75, 16, 12.5));

    public OrchestraChairBlock(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        Vector3d center = new Vector3d(pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5);
        return SeatEntity.create(level, pos, center, player, state.getValue(FACING));
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case NORTH -> NORTH;
            case SOUTH -> SOUTH;
            case EAST -> EAST;
            case WEST -> WEST;
            default -> SEAT;
        };
    }

}
