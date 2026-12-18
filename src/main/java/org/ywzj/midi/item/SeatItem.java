package org.ywzj.midi.item;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.ywzj.midi.block.AABlock;
import org.ywzj.midi.block.BedrockInstrumentBlock;
import org.ywzj.midi.block.HorizontalBlock;
import org.ywzj.midi.block.piano.PianoBlock;
import org.ywzj.midi.entity.SeatEntity;

import java.util.function.Supplier;

public class SeatItem extends Item {

    private static final double FRONT_CLEARANCE = 0.5;
    private final Supplier<EntityType<SeatEntity>> type;

    public SeatItem(Supplier<EntityType<SeatEntity>> type) {
        super(new Properties());
        this.type = type;
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof PianoBlock || state.getBlock() instanceof BedrockInstrumentBlock || state.getBlock() instanceof AABlock)) {
            return InteractionResult.PASS;
        }

        Direction front = state.getValue(HorizontalBlock.FACING);
        AABB bounds = state.getShape(level, pos).bounds().move(pos);
        double depth = front.getAxis() == Direction.Axis.X ? bounds.getXsize() : bounds.getZsize();
        Vec3 center = new Vec3(bounds.getCenter().x, pos.getY(), bounds.getCenter().z);
        return place(context.getPlayer(), stack, center.relative(front, depth / 2 + FRONT_CLEARANCE),
                front.getOpposite().toYRot());
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.FAIL;
        }

        BlockPos pos = context.getClickedPos();
        Direction face = context.getClickedFace();
        Vec3 hit = context.getClickLocation();
        Vec3 center = face == Direction.UP ? hit : Vec3.atBottomCenterOf(pos.relative(face));
        float yaw = player.getYRot();
        if (player.isShiftKeyDown()) {
            BlockPos grid = face == Direction.UP ? pos : pos.relative(face);
            center = new Vec3(grid.getX() + 0.5, center.y, grid.getZ() + 0.5);
            yaw = player.getDirection().toYRot();
        }
        return place(player, context.getItemInHand(), center, yaw);
    }

    public InteractionResult placeAtInstrument(Player player, ItemStack stack, Vec3 origin, AABB localBounds, float yaw) {
        // 琴键位于局部坐标的 -Z 侧，琴凳对准琴键中点，偏移量随乐器一起旋转。
        Vec3 offset = new Vec3(localBounds.getCenter().x, 0, localBounds.minZ - FRONT_CLEARANCE);
        return place(player, stack, origin.add(offset.yRot((float) Math.toRadians(-yaw))), yaw);
    }

    private InteractionResult place(Player player, ItemStack stack, Vec3 center, float yaw) {
        if (player == null || player.isSpectator()) {
            return InteractionResult.FAIL;
        }
        Level level = player.level();
        BlockPos pos = BlockPos.containing(center);
        if (!level.isInWorldBounds(pos) || !level.mayInteract(player, pos) || !player.mayUseItemAt(pos, Direction.UP, stack)) {
            return InteractionResult.FAIL;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }

        SeatEntity seat = new SeatEntity(type.get(), level);
        seat.moveTo(center.x, center.y, center.z, yaw, 0);
        AABB bounds = seat.getBoundingBox().deflate(1.0E-5);
        if (!level.noCollision(seat, bounds) || !level.getEntitiesOfClass(SeatEntity.class, bounds).isEmpty() || !level.addFreshEntity(seat)) {
            return InteractionResult.FAIL;
        }
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        return InteractionResult.CONSUME;
    }
}
