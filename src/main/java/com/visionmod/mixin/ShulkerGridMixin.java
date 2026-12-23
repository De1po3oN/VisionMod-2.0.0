package com.visionmod.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.visionmod.VisionShulkerGrid;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractContainerScreen.class)
public abstract class ShulkerGridMixin {
    @WrapOperation(method = "renderTooltip", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;getTooltipFromContainerItem(Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;"))
    private List<Component> visionmod$shulkerText(AbstractContainerScreen<?> screen, ItemStack stack,
            Operation<List<Component>> original, @Share("grid") LocalRef<VisionShulkerGrid> image) {
        var grid = VisionShulkerGrid.forStack(stack);
        if (grid == null || stack.getTooltipImage().isPresent()) return original.call(screen, stack);
        var lines = VisionShulkerGrid.withoutSummary(stack, () -> original.call(screen, stack));
        if (!lines.isEmpty()) image.set(grid);
        return lines;
    }

    // Minecraft measures and positions the image and remaining text in one deferred tooltip.
    @ModifyExpressionValue(method = "renderTooltip", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/item/ItemStack;getTooltipImage()Ljava/util/Optional;"))
    private Optional<TooltipComponent> visionmod$shulkerImage(Optional<TooltipComponent> original,
            @Share("grid") LocalRef<VisionShulkerGrid> image) {
        return original.isPresent() ? original : Optional.ofNullable(image.get());
    }
}
