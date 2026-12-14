package com.visionmod.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.visionmod.VisionQuickUse;
import com.visionmod.VisionAdvanced;
import com.visionmod.VisionModClient;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Unique;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class QuickUseMixin {
    @Inject(method="handleKeybinds",at=@At("HEAD"))
    private void visionmod$chooseClutchItem(CallbackInfo ci) {
        VisionQuickUse.handleSwap((Minecraft)(Object)this);
    }

    @Unique private int visionmod$pearlUser = -1;

    // A new vanilla use starts a new delay, even if a block consumes the interaction.
    @Inject(method="startUseItem",at=@At("HEAD"))
    private void visionmod$clearPearl(CallbackInfo ci) {
        visionmod$pearlUser = -1;
    }

    @WrapOperation(method="startUseItem",at=@At(value="INVOKE",
        target="Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;useItem(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult visionmod$trackPearl(MultiPlayerGameMode mode, Player player,
            InteractionHand hand, Operation<InteractionResult> original) {
        // Check before use, because throwing the last pearl empties its slot.
        boolean pearl = VisionModClient.enabled && VisionAdvanced.pearlClutch
            && hand == InteractionHand.MAIN_HAND && player.getMainHandItem().is(Items.ENDER_PEARL);
        InteractionResult result = original.call(mode, player, hand);
        if (pearl && result instanceof InteractionResult.Success) visionmod$pearlUser = player.getId();
        return result;
    }

    @ModifyExpressionValue(method="handleKeybinds",at=@At(value="FIELD",
        target="Lnet/minecraft/client/Minecraft;rightClickDelay:I",opcode=org.objectweb.asm.Opcodes.GETFIELD))
    private int visionmod$heldRepeat(int delay) {
        Minecraft mc = (Minecraft)(Object)this;
        if (visionmod$pearlUser != -1 && mc.player != null && mc.player.getId() == visionmod$pearlUser
                && VisionQuickUse.canFollowPearl(mc, delay)) return 0;
        return VisionQuickUse.repeatDelay(mc,delay);
    }
}
