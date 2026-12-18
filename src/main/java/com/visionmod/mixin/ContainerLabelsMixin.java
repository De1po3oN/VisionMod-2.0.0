package com.visionmod.mixin;

import com.visionmod.VisionPacks;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Only replace the vanilla charcoal label color in container and player inventories. */
@Mixin({AbstractContainerScreen.class, InventoryScreen.class})
abstract class ContainerLabelsMixin {
    @ModifyConstant(method="renderLabels", constant=@Constant(intValue=0xff404040), require=0)
    private int visionmod$containerLabel(int color){
        return VisionPacks.containerLabelColor(color);
    }
}
