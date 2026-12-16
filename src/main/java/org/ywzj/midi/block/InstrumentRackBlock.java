package org.ywzj.midi.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.ywzj.midi.blockentity.InstrumentRackBlockEntity;
import org.ywzj.midi.gui.ScreenManager;
import org.ywzj.midi.item.InstrumentItem;
import org.ywzj.midi.item.InstrumentToolItem;

import java.util.List;

import static org.ywzj.midi.blockentity.InstrumentRackBlockEntity.firstColumn;

public class InstrumentRackBlock extends HorizontalBlock implements EntityBlock {

    private static final IntegerProperty COLUMN = IntegerProperty.create("column", 0, 4);
    private static final IntegerProperty ROW = IntegerProperty.create("row", 0, 2);
    private static final int CENTER = 2;
    private static final VoxelShape ALONG_X = box(0, 0, 3, 16, 16, 13);
    private static final VoxelShape ALONG_Z = box(3, 0, 0, 13, 16, 16);

    public InstrumentRackBlock(Properties properties) {
        super(properties.pushReaction(PushReaction.BLOCK));
        registerDefaultState(defaultBlockState().setValue(COLUMN, CENTER).setValue(ROW, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(COLUMN, ROW);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    private static boolean isRoot(BlockState state) {
        return state.getValue(COLUMN) == CENTER && state.getValue(ROW) == 0;
    }

    private static BlockPos root(BlockState state, BlockPos pos) {
        return pos.relative(state.getValue(FACING).getCounterClockWise(), CENTER - state.getValue(COLUMN))
                .below(state.getValue(ROW));
    }

    @Override
    public InstrumentRackBlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return isRoot(state) ? new InstrumentRackBlockEntity(pos, state) : null;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos above = context.getClickedPos().above();
        return free(context.getLevel(), above) ? super.getStateForPlacement(context) : null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof InstrumentRackBlockEntity rack) {
            rack.configure(hasRoom(rack, 3) ? 3 : 1, 0, new int[6]);
            updateParts(rack);
        }
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof InstrumentRackBlockEntity rack) {
            updateParts(rack);
        }
    }

    private static boolean free(Level level, BlockPos pos) {
        return !level.isOutsideBuildHeight(pos) && level.getWorldBorder().isWithinBounds(pos)
                && level.hasChunkAt(pos) && level.isEmptyBlock(pos);
    }

    public static boolean hasRoom(InstrumentRackBlockEntity rack, int count) {
        var level = rack.getLevel();
        var state = rack.getBlockState();
        Direction right = state.getValue(FACING).getCounterClockWise();
        for (int x = firstColumn(count); x < firstColumn(count) + count; x++) {
            for (int y = 0; y < rack.rows(); y++) {
                BlockPos pos = rack.getBlockPos().relative(right, x).above(y);
                if (!level.hasChunkAt(pos)) {
                    return false;
                }
                if (level.getBlockState(pos) != state.setValue(COLUMN, CENTER + x).setValue(ROW, y) && !free(level, pos)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean contains(InstrumentRackBlockEntity rack, BlockState part) {
        int index = part.getValue(COLUMN) - CENTER - firstColumn(rack.capacity());
        return index >= 0 && index < rack.capacity() && part.getValue(ROW) < rack.rows();
    }

    public static void updateParts(InstrumentRackBlockEntity rack) {
        Level level = rack.getLevel();
        BlockState state = rack.getBlockState();
        Direction right = state.getValue(FACING).getCounterClockWise();
        boolean remove = level.getBlockState(rack.getBlockPos()) != state;
        for (int x = -2; x <= 2; x++) {
            for (int y = 0; y < 3; y++) {
                if (x == 0 && y == 0) {
                    continue;
                }
                BlockPos pos = rack.getBlockPos().relative(right, x).above(y);
                BlockState part = state.setValue(COLUMN, CENTER + x).setValue(ROW, y);
                if (!remove && contains(rack, part)) {
                    if (free(level, pos)) {
                        level.setBlockAndUpdate(pos, part);
                    }
                } else if (level.getBlockState(pos) == part) {
                    level.removeBlock(pos, false);
                }
            }
        }
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? ALONG_X : ALONG_Z;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(root(state, pos)) instanceof InstrumentRackBlockEntity rack)) {
            return InteractionResult.PASS;
        }
        int slot = state.getValue(COLUMN) - CENTER - firstColumn(rack.capacity());
        if (slot < 0 || slot >= rack.capacity()) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        ItemStack displayed = rack.getInstrument(slot);
        if (hand == InteractionHand.MAIN_HAND && held.isEmpty() && (player.isShiftKeyDown()
                || (displayed.isEmpty() && !(player.getOffhandItem().getItem() instanceof InstrumentItem)))) {
            if (level.isClientSide) {
                ScreenManager.openRackScreen(rack, slot);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (hand == InteractionHand.MAIN_HAND && (held.isEmpty() || held.getItem() instanceof InstrumentToolItem)
                && player.getOffhandItem().getItem() instanceof InstrumentItem) {
            held = player.getOffhandItem();
        }
        if (held.getItem() instanceof InstrumentItem) {
            if (!displayed.isEmpty()) {
                return InteractionResult.CONSUME;
            }
            var instrument = InstrumentItem.resolveInstrument(held);
            if (instrument == null || !"item".equals(instrument.getData().getItemType())) {
                return InteractionResult.FAIL;
            }
            if (!level.isClientSide) {
                if (!rack.setInstrument(slot, held.copyWithCount(1))) {
                    player.displayClientMessage(Component.translatable("ui.ywzj_midi.rack_space"), true);
                    return InteractionResult.CONSUME;
                }
                if (!player.getAbilities().instabuild) {
                    held.shrink(1);
                }
                level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1, 1);
            }
        } else if (hand == InteractionHand.MAIN_HAND && held.isEmpty() && !displayed.isEmpty()) {
            if (!level.isClientSide && rack.setInstrument(slot, ItemStack.EMPTY)) {
                player.setItemInHand(hand, displayed);
                level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1, 1);
            }
        } else {
            return InteractionResult.PASS;
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        return isRoot(state) ? super.getDrops(state, builder) : List.of();
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock()) && !level.isClientSide
                && (isRoot(state) || level.getBlockState(root(state, pos)).is(this))
                && level.getBlockEntity(root(state, pos)) instanceof InstrumentRackBlockEntity rack) {
            if (isRoot(state)) {
                for (int i = 0; i < rack.capacity(); i++) popResource(level, pos, rack.getInstrument(i));
                updateParts(rack);
            } else if (level.getBlockState(rack.getBlockPos()) == rack.getBlockState() && contains(rack, state)) {
                level.destroyBlock(rack.getBlockPos(), true);
            }
        }
        super.onRemove(state, level, pos, newState, moving);
    }

}
