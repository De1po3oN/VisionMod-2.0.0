package com.visionmod.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.visionmod.TapeMouse;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(Minecraft.class)
abstract class TapeMouseMixin {
    // Limit this to gameplay input. No OS mouse events, held keys or extra packets.
    @WrapOperation(method = "handleKeybinds",
        slice = @Slice(from = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z")),
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;consumeClick()Z"))
    private boolean visionmod$tapeClick(KeyMapping key, Operation<Boolean> original) {
        return TapeMouse.consume((Minecraft)(Object)this, key, original.call(key));
    }
}
