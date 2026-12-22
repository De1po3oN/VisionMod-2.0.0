package com.visionmod.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.visionmod.CombatModule;
import com.visionmod.VisionAppearance;
import com.visionmod.VisionModClient;
import com.visionmod.VisionNameEquipment;
import net.minecraft.world.entity.player.Player;
import com.visionmod.VisionPlayerTag;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
public abstract class PlayerHeartsMixin {
    @Unique
    private static final Map<AvatarRenderState, Component> visionmod$labels = new WeakHashMap<>();

    @Unique
    private static final Map<AvatarRenderState, VisionNameEquipment> visionmod$equipment = new WeakHashMap<>();

    @Inject(
        method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
        at = @At("TAIL"), require = 1
    )
    private void visionmod$captureHealth(Avatar player, AvatarRenderState state, float partialTick, CallbackInfo ci) {
        boolean detailed = CombatModule.NAMETAGS.active();
        // Follow vanilla team and visibility rules. Never recreate a hidden name.
        if ((!detailed && !VisionModClient.isHeartsEnabled()) || VisionAppearance.entityNamesHidden()
                || state.nameTag == null || state.isInvisible || player.isInvisible()) {
            visionmod$labels.remove(state);
            visionmod$equipment.remove(state);
            return;
        }
        visionmod$labels.put(state, VisionPlayerTag.label(player, detailed));
        if (detailed && player instanceof Player other && !other.isSpectator()) {
            visionmod$equipment.computeIfAbsent(state, s -> new VisionNameEquipment()).read(other);
        } else visionmod$equipment.remove(state);
    }

    @Inject(
        method = "submitNameTag(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
        at = @At("TAIL"), require = 1
    )
    private void visionmod$drawHearts(AvatarRenderState state, PoseStack matrices, SubmitNodeCollector queue,
                                      CameraRenderState camera, CallbackInfo ci) {
        if (state.nameTagAttachment == null || state.nameTag == null || state.isInvisible
                || VisionAppearance.entityNamesHidden() || !VisionModClient.enabled) return;
        Component label = visionmod$labels.get(state);
        if (label == null) return;
        // AvatarRenderer moves the name one line above a scoreboard, then restores its pose.
        double height = state.scoreText == null ? 0.30 : 0.30 + 9 * 1.15 * 0.025;
        var anchor = state.nameTagAttachment.add(0, height, 0);
        int offset = state.showExtraEars ? -10 : 0;
        queue.submitNameTag(matrices, anchor, offset, label, !state.isDiscrete, state.lightCoords, state.distanceToCameraSq, camera);
        if (CombatModule.NAMETAGS.active()) {
            var gear = visionmod$equipment.get(state);
            if (gear != null) gear.submit(matrices, queue, camera, anchor, offset);
        }
    }
}
