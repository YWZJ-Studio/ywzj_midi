package org.ywzj.midi.entity;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import org.joml.Quaternionf;
import org.ywzj.midi.api.entity.OBBEntity;
import org.ywzj.midi.structure.OBB;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public abstract class PlaceableEntity extends Entity implements OBBEntity {

    private static final double PUSH_STRENGTH = 0.01D;
    private static final double HORIZONTAL_FRICTION = 0.5D;
    protected List<OBB> obbs = List.of();
    private final Set<Integer> supportedEntities = new HashSet<>();
    private Vec3 movementThisTick = Vec3.ZERO;

    protected PlaceableEntity(EntityType<? extends PlaceableEntity> type, Level level) {
        super(type, level);
    }

    public abstract void dropAsItem();

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public void tick() {
        super.tick();
        supportedEntities.clear();
        updateOBBs();
        if (!this.isNoGravity()) {
            this.setDeltaMovement(this.getDeltaMovement().add(0.0D, -0.04D, 0.0D));
        }
        Vec3 previousPosition = this.position();
        this.move(MoverType.SELF, this.getDeltaMovement());
        movementThisTick = this.position().subtract(previousPosition);
        updateOBBs();
        Vec3 movement = this.getDeltaMovement();
        this.setDeltaMovement(movement.x * HORIZONTAL_FRICTION, movement.y * 0.98D, movement.z * HORIZONTAL_FRICTION);
        for (Entity entity : this.level().getEntities(this, this.getBoundingBox().inflate(0.001), EntitySelector.NO_SPECTATORS)) {
            support(entity);
        }
    }

    @Override
    public void updateOBBs() {
        this.setBoundingBox(this.makeBoundingBox());
    }

    @Override
    public List<OBB> getOBBs() {
        if (obbs == null || obbs.isEmpty()) {
            return List.of(OBB.fromAABB(super.makeBoundingBox()));
        }
        // 与模型渲染的 -yaw 保持一致。
        Quaternionf rotation = new Quaternionf().rotationY((float) Math.toRadians(-this.getYRot()));
        return obbs.stream().map(obb -> obb.transform(this.position(), rotation)).toList();
    }

    @Override
    protected AABB makeBoundingBox() {
        // Entity 构造期间局部结构尚未初始化。
        return obbs == null || obbs.isEmpty() ? super.makeBoundingBox() : OBB.toAABB(getOBBs());
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean shouldBeSaved() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return true;
    }

    @Override
    public void push(Entity entity) {
        support(entity);
    }

    public void support(Entity entity) {
        if (this.isRemoved() || entity.isRemoved() || this.noPhysics || entity.noPhysics || entity.isSpectator() || entity instanceof PlaceableEntity || entity.isPassenger() || this.isPassengerOfSameVehicle(entity)) {
            return;
        }
        if (this.level().isClientSide && !(entity instanceof Player player && player.isLocalPlayer())) {
            return;
        }
        if (supportedEntities.contains(entity.getId())) {
            return;
        }
        boolean pushed = false;
        boolean carried = false;
        List<OBB> obbs = getOBBs();
        for (OBB obb : obbs) {
            Vec3 mtv = new Vec3(obb.calculateMTV(entity.getBoundingBox()));
            if (mtv.lengthSqr() < 1.0E-12) {
                continue;
            }
            supportedEntities.add(entity.getId());
            if (mtv.y < 0) {
                mtv = new Vec3(obb.calculateHorizontalMTV(entity.getBoundingBox()));
            }
            if (!pushed && mtv.horizontalDistanceSqr() > 1.0E-12 && !this.level().isClientSide
                    && entity instanceof Player player && player.isShiftKeyDown()) {
                Vec3 push = new Vec3(mtv.x, 0, mtv.z).normalize().scale(-PUSH_STRENGTH);
                this.setDeltaMovement(this.getDeltaMovement().add(push));
                this.hasImpulse = true;
                pushed = true;
            }
            if (mtv.y > 0) {
                entity.setOnGround(true);
                entity.fallDistance = 0;
                Vec3 velocity = entity.getDeltaMovement();
                entity.setDeltaMovement(velocity.x, Math.max(0, velocity.y), velocity.z);
                if (!carried) {
                    mtv = mtv.add(movementThisTick.x, 0, movementThisTick.z);
                    carried = true;
                }
            } else if (mtv.horizontalDistanceSqr() > 1.0E-12) {
                Vec3 normal = new Vec3(mtv.x, 0, mtv.z).normalize();
                Vec3 velocity = entity.getDeltaMovement();
                double inwardSpeed = velocity.dot(normal);
                if (inwardSpeed < 0) {
                    entity.setDeltaMovement(velocity.subtract(normal.scale(inwardSpeed)));
                }
            }
            entity.setPos(entity.position().add(mtv));
        }
    }

    @Override
    public void push(double x, double y, double z) {}
}
