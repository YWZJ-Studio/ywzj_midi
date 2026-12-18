package org.ywzj.midi.entity;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.ywzj.midi.all.AllEntities;
import org.ywzj.midi.all.AllItems;
import org.ywzj.midi.structure.OBB;

import java.util.List;

public class SeatEntity extends PlaceableEntity {

    private static final List<OBB> BENCH = List.of(
            box(-7.5, 0, -4.75, 7.5, 9.5, 4.75));
    private static final List<OBB> CHAIR = List.of(
            box(-5, 0, -5.75, 5, 9, 5.75),
            box(-4.5, 9, -7.25, 4.5, 16, -3.25));

    private static OBB box(double x1, double y1, double z1, double x2, double y2, double z2) {
        return OBB.fromAABB(new AABB(x1 / 16, y1 / 16, z1 / 16, x2 / 16, y2 / 16, z2 / 16));
    }

    public SeatEntity(EntityType<? extends SeatEntity> type, Level level) {
        super(type, level);
        obbs = isBench() ? BENCH : CHAIR;
        updateOBBs();
    }

    public boolean isBench() {
        return getType() == AllEntities.PIANO_BENCH.get();
    }

    @Override
    protected void defineSynchedData() {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (player.isShiftKeyDown()) {
            if (hand == InteractionHand.OFF_HAND) {
                dropAsItem();
            }
        } else if (!level().isClientSide && !isVehicle() && !player.isPassenger()) {
            player.startRiding(this);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public ItemStack getPickResult() {
        return new ItemStack(isBench() ? AllItems.PIANO_BENCH.get() : AllItems.ORCHESTRA_CHAIR.get());
    }

    @Override
    public void dropAsItem() {
        if (!level().isClientSide && !isRemoved()) {
            ejectPassengers();
            spawnAtLocation(getPickResult());
            discard();
        }
    }

    @Override
    public double getPassengersRidingOffset() {
        return 0.3;
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity entity) {
        Direction original = this.getDirection();
        Direction[] offsets = {original, original.getClockWise(), original.getCounterClockWise(), original.getOpposite()};
        for (Direction dir : offsets) {
            Vec3 safeVec = DismountHelper.findSafeDismountLocation(entity.getType(), this.level(), this.blockPosition().relative(dir), false);
            if (safeVec != null) {
                return safeVec.add(0, 0.25, 0);
            }
        }
        return super.getDismountLocationForPassenger(entity);
    }

    @Override
    protected void addPassenger(Entity entity) {
        super.addPassenger(entity);
        entity.setYRot(this.getYRot());
    }

    @Override
    public void positionRider(Entity entity, Entity.MoveFunction function) {
        super.positionRider(entity, function);
        this.clampYaw(entity);
    }

    @Override
    public void onPassengerTurned(Entity entity) {
        this.clampYaw(entity);
    }

    private void clampYaw(Entity passenger) {
        passenger.setYBodyRot(this.getYRot());
        float wrappedYaw = Mth.wrapDegrees(passenger.getYRot() - this.getYRot());
        float clampedYaw = Mth.clamp(wrappedYaw, -120.0F, 120.0F);
        passenger.yRotO += clampedYaw - wrappedYaw;
        passenger.setYRot(passenger.getYRot() + clampedYaw - wrappedYaw);
        passenger.setYHeadRot(passenger.getYRot());
    }
}
