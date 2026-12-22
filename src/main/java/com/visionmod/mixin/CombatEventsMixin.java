package com.visionmod.mixin;

import com.visionmod.VisionCombatHud;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class CombatEventsMixin {
    @Inject(method="handleDamageEvent",at=@At("TAIL"))
    private void visionmod$damage(ClientboundDamageEventPacket packet,CallbackInfo ci){
        VisionCombatHud.damage(packet);
    }

    @Inject(method="handleSetEntityData",at=@At("TAIL"))
    private void visionmod$health(ClientboundSetEntityDataPacket packet,CallbackInfo ci){
        VisionCombatHud.healthChanged(packet.id());
    }

    @Inject(method="handlePlayerCombatKill",at=@At("TAIL"))
    private void visionmod$death(ClientboundPlayerCombatKillPacket packet,CallbackInfo ci){
        VisionCombatHud.death(packet);
    }
}
