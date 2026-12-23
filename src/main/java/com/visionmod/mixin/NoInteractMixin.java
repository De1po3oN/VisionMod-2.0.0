package com.visionmod.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.visionmod.VisionFilter;
import com.visionmod.VisionVault;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
abstract class NoInteractMixin {
    // Skip just the block call before prediction. PASS keeps normal item use in both hands.
    @WrapOperation(method="startUseItem",at=@At(value="INVOKE",
        target="Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;useItemOn(Lnet/minecraft/client/player/LocalPlayer;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult visionmod$useBlock(MultiPlayerGameMode gameMode,LocalPlayer player,InteractionHand hand,
                                                 BlockHitResult hit,Operation<InteractionResult> original){
        if(VisionVault.handlesKey(player,hand,hit) || VisionFilter.skipBlock(player,hit))return InteractionResult.PASS;
        return original.call(gameMode,player,hand,hit);
    }
}
