package com.visionmod.mixin;

import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(RenderType.class)
public interface VisionRenderTypeAccess {
    @Invoker("create")
    static RenderType visionmod$create(String name,RenderSetup setup){throw new AssertionError();}
}
