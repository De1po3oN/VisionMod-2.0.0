package com.visionmod.mixin;

import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemCooldowns;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Read the client's server-synchronized cooldown clock, including custom cooldown groups. */
@Mixin(ItemCooldowns.class)
public interface ShieldCooldownAccess {
    @Accessor("cooldowns") Map<Identifier, ?> visionmod$cooldowns();
    @Accessor("tickCount") int visionmod$tickCount();
}
