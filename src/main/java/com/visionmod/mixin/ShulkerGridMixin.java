package com.visionmod.mixin;

import com.visionmod.VisionShulkerGrid;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(AbstractContainerScreen.class)
public abstract class ShulkerGridMixin {
    @Shadow protected Slot hoveredSlot;

    // Change the single deferred tooltip only when vanilla would have shown it.
    @ModifyArgs(method = "renderTooltip", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphics;setTooltipForNextFrame(Lnet/minecraft/client/gui/Font;Ljava/util/List;Ljava/util/Optional;IILnet/minecraft/resources/Identifier;)V"))
    private void visionmod$shulkerGrid(Args args) {
        if (hoveredSlot == null || args.<Optional<?>>get(2).isPresent()) return;
        List<Component> lines = args.get(1);
        if (lines.isEmpty()) return;
        var grid = VisionShulkerGrid.forStack(hoveredSlot.getItem());
        if (grid == null) return;
        args.set(1, VisionShulkerGrid.withoutSummary(lines));
        args.set(2, Optional.of(grid));
    }
}
