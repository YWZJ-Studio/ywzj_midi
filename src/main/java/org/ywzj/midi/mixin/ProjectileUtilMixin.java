package org.ywzj.midi.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.ywzj.midi.api.entity.OBBEntity;
import org.ywzj.midi.client.OBBPickBox;

@Mixin(ProjectileUtil.class)
public abstract class ProjectileUtilMixin {

    // 在原版比较距离前逐个检测 OBB，让准星能透过空隙选中后方实体。
    @Redirect(
            method = "getEntityHitResult(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/EntityHitResult;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getBoundingBox()Lnet/minecraft/world/phys/AABB;")
    )
    private static AABB ywzjMidi$pickBox(Entity entity) {
        AABB bounds = entity.getBoundingBox();
        return entity instanceof OBBEntity obb ? new OBBPickBox(bounds, obb) : bounds;
    }

}
