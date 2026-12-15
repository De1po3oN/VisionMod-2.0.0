package com.visionmod.mixin;

import com.visionmod.VisionFilter;
import net.minecraft.client.renderer.debug.EntityHitboxDebugRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityHitboxDebugRenderer.class)
abstract class HitboxFilterMixin {
    @Inject(method="showHitboxes",at=@At("HEAD"),cancellable=true)
    private void visionmod$filterHitbox(Entity entity,float tickDelta,boolean server,CallbackInfo ci){
        if(VisionFilter.hideHitbox(entity))ci.cancel();
    }
}
