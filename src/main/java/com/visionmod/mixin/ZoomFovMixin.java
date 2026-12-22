package com.visionmod.mixin;

import com.visionmod.VisionZoom;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class ZoomFovMixin {
    // All projections during a frame use the same value.
    @Inject(method = "render", at = @At("HEAD"))
    private void visionmod$updateZoom(DeltaTracker ticks, boolean renderLevel, CallbackInfo ci) {
        VisionZoom.frame(Minecraft.getInstance());
    }

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void visionmod$zoom(Camera camera, float tick, boolean world,
                               CallbackInfoReturnable<Float> cir) {
        if (!world) return; // Keep hands and screen effects at their usual size.
        float factor = VisionZoom.factor(Minecraft.getInstance());
        if (factor != 1f) cir.setReturnValue(cir.getReturnValue() * factor);
    }
}
