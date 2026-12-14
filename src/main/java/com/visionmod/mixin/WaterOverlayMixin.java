package com.visionmod.mixin;

import com.visionmod.VisionModClient;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenEffectRenderer.class)
public abstract class WaterOverlayMixin {
    @Inject(method="renderWater",at=@At("HEAD"),cancellable=true)
    private static void visionmod$clearWater(CallbackInfo ci){
        if(VisionModClient.isWaterEnabled())ci.cancel();
    }
}
