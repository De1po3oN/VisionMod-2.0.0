package com.visionmod.mixin;

import java.util.Set;
import java.util.UUID;
import net.minecraft.world.level.block.entity.vault.VaultSharedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(VaultSharedData.class)
public interface VaultSharedAccess {
    @Invoker("getConnectedPlayers")
    Set<UUID> visionmod$connectedPlayers();
}
