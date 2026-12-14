package com.visionmod.mixin;

import com.visionmod.VisionModClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
    @ModifyVariable(method="getBuffer",at=@At("HEAD"),argsOnly=true)
    private FogRenderer.FogMode visionmod$liquidBuffer(FogRenderer.FogMode mode) {
        if(mode!=FogRenderer.FogMode.WORLD || !VisionModClient.enabled)return mode;
        var renderer=Minecraft.getInstance().gameRenderer;
        if(renderer==null)return mode;
        FogType fluid=renderer.getMainCamera().getFluidInCamera();
        if((fluid==FogType.WATER && VisionModClient.isWaterEnabled()) ||
           (fluid==FogType.LAVA && VisionModClient.isLavaEnabled()))return FogRenderer.FogMode.NONE;
        return mode;
    }
}
