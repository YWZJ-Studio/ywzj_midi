package org.ywzj.midi.client;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.ywzj.midi.api.entity.OBBEntity;
import org.ywzj.midi.structure.OBB;

import java.util.Optional;

/** 仅用于准星射线检测单个候选实体。 */
public final class OBBPickBox extends AABB {

    private final OBBEntity entity;

    public OBBPickBox(AABB bounds, OBBEntity entity) {
        super(bounds.minX, bounds.minY, bounds.minZ, bounds.maxX, bounds.maxY, bounds.maxZ);
        this.entity = entity;
    }

    @Override
    public AABB inflate(double radius) {
        // 忽略原版的选取半径，避免扩大 OBB 的命中范围。
        return this;
    }

    @Override
    public Optional<Vec3> clip(Vec3 start, Vec3 end) {
        if (!super.contains(start) && super.clip(start, end).isEmpty()) {
            return Optional.empty();
        }
        Vec3 delta = end.subtract(start);
        double nearest = Double.POSITIVE_INFINITY;
        for (OBB box : entity.getOBBs()) {
            nearest = Math.min(nearest, box.clipFraction(start, delta));
            if (nearest == 0) {
                return Optional.of(start);
            }
        }
        return Double.isFinite(nearest) ? Optional.of(start.lerp(end, nearest)) : Optional.empty();
    }

    @Override
    public boolean contains(Vec3 point) {
        if (!super.contains(point)) {
            return false;
        }
        for (OBB box : entity.getOBBs()) {
            if (box.clipFraction(point, Vec3.ZERO) == 0) {
                return true;
            }
        }
        return false;
    }

}
