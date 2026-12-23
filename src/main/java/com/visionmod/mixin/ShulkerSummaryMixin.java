package com.visionmod.mixin;

import com.visionmod.VisionShulkerGrid;
import java.util.function.Consumer;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemContainerContents.class)
public abstract class ShulkerSummaryMixin {
    // Skip only the vanilla item list, before tooltip callbacks can wrap or translate it.
    @Inject(method = "addToTooltip", at = @At("HEAD"), cancellable = true)
    private void visionmod$skipList(Item.TooltipContext context, Consumer<Component> lines,
            TooltipFlag flag, DataComponentGetter components, CallbackInfo ci) {
        if (VisionShulkerGrid.replacesSummary(components)) ci.cancel();
    }
}
