package com.visionmod.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.world.item.ItemCooldowns$CooldownInstance")
public interface ShieldDeadlineAccess {
    @Accessor("endTime") int visionmod$endTime();
}
