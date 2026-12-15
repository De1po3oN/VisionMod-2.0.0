package com.visionmod.mixin;

import com.visionmod.VisionCameraBlur;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class CameraBlurMixin {
    @Unique private float visionmod$worldFov;
    @ModifyArg(method="renderLevel",at=@At(value="INVOKE",target="Lnet/minecraft/client/renderer/GameRenderer;getProjectionMatrix(F)Lorg/joml/Matrix4f;"),index=0)
    private float visionmod$captureFov(float fov){
        visionmod$worldFov=fov;
        com.visionmod.VisionWorldLyrics.captureFov(fov);
        return fov;
    }
    @Inject(method="renderLevel",at=@At(value="INVOKE",target="Lnet/minecraft/client/renderer/GameRenderer;renderItemInHand(FZLorg/joml/Matrix4f;)V"))
    private void visionmod$beforeHands(DeltaTracker ticks,CallbackInfo ci){
        var mc=Minecraft.getInstance();
        var camera=mc.gameRenderer.getMainCamera();
        VisionCameraBlur.render(mc,camera,visionmod$worldFov);
    }
    @Inject(method="close",at=@At("HEAD"))
    private void visionmod$releaseBlur(CallbackInfo ci){VisionCameraBlur.close();}
}
