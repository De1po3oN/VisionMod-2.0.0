package com.visionmod.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.visionmod.VisionQuickUse;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class QuickUseMixin {
    @Inject(method="handleKeybinds",at=@At("HEAD"))
    private void visionmod$chooseClutchItem(CallbackInfo ci) {
        VisionQuickUse.handleSwap((Minecraft)(Object)this);
    }

    @ModifyExpressionValue(method="handleKeybinds",at=@At(value="FIELD",
        target="Lnet/minecraft/client/Minecraft;rightClickDelay:I",opcode=org.objectweb.asm.Opcodes.GETFIELD))
    private int visionmod$crystalRepeat(int delay) {
        return VisionQuickUse.repeatDelay((Minecraft)(Object)this,delay);
    }
}
