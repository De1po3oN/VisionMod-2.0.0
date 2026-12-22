package com.visionmod.mixin;

import com.visionmod.VisionWarnings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class TotemEventMixin {
    // TAIL runs on the client thread, after vanilla has dispatched the event.
    @Inject(method = "handleEntityEvent", at = @At("TAIL"))
    private void visionmod$totem(ClientboundEntityEventPacket packet, CallbackInfo ci) {
        if (packet.getEventId() != EntityEvent.PROTECTED_FROM_DEATH) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && packet.getEntity(mc.level) instanceof LivingEntity entity)
            VisionWarnings.popped(mc, entity);
    }
}
