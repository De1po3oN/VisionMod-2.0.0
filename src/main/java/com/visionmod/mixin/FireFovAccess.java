package com.visionmod.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(GameRenderer.class)
public interface FireFovAccess {
    @Invoker("getFov")
    float visionmod$fireFov(Camera camera, float partialTick, boolean changing);
}
