package com.visionmod.mixin;

import com.visionmod.VisionAdvanced;
import com.visionmod.VisionModClient;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
public abstract class NoMovementMixin {
    @Inject(method="extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",at=@At("TAIL"))
    private void visionmod$quietPose(Avatar avatar, AvatarRenderState state, float partial, CallbackInfo ci) {
        if (!VisionModClient.enabled || !VisionAdvanced.noMovement || !(avatar instanceof Player)
            || state.isSpectator || state.deathTime > 0 || avatar.isSleeping()) return;
        state.walkAnimationSpeed *= .055f;
        state.capeFlap *= .06f;
        state.capeLean *= .06f;
        state.capeLean2 *= .06f;
        state.attackTime = 0;
        // Keep normal breathing, facing and item poses. The nod decays within the hurt animation.
        if (avatar.hurtTime > 0 && avatar.hurtDuration > 0) {
            float t = Math.clamp((avatar.hurtTime - partial) / avatar.hurtDuration, 0f, 1f);
            state.xRot += 4f * (float)Math.sin(Math.PI * t) * t;
        }
    }
}
