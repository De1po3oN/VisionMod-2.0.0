package com.visionmod.mixin;

import com.visionmod.VisionWarnings;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
abstract class ReserveTotemSlotMixin {
    @Inject(method = "renderSlot", at = @At("TAIL"))
    private void visionmod$reserve(GuiGraphics graphics, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        VisionWarnings.highlight(graphics, slot);
    }
}
