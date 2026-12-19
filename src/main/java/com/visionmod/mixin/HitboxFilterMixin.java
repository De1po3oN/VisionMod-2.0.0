package com.visionmod.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.visionmod.VisionAdvanced;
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

    // Only the client bounding box and origin share white in 1.21.11.
    // Keep the eye line, view vector and server diagnostics in their own colors.
    @ModifyExpressionValue(method="showHitboxes",at=@At(value="CONSTANT",args="intValue=-1"))
    private int visionmod$hitboxColor(int original){
        return VisionFilter.HITBOXES.active()?VisionAdvanced.hitboxColor:original;
    }
}
