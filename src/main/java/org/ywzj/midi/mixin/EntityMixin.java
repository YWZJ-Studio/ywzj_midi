package org.ywzj.midi.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.ywzj.midi.entity.PlaceableEntity;

@Mixin(Entity.class)
public abstract class EntityMixin {

    @Inject(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void onPushPlaceable(Entity entity, CallbackInfo ci) {
        if (!((Object) this instanceof PlaceableEntity) && entity instanceof PlaceableEntity placed) {
            placed.support((Entity) (Object) this);
            ci.cancel();
        }
    }

}
