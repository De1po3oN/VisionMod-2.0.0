package com.visionmod.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.visionmod.CombatModule;
import com.visionmod.EffectMath;
import com.visionmod.VisionAppearance;
import com.visionmod.VisionMotionEffects;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Client-only hand-swing offset; vanilla swing and item interactions still run.
 * The hook is isolated from server mechanics and off by default.
 */
@Mixin(ItemInHandRenderer.class)
public abstract class VisionSwingAnimationMixin {
    @Unique
    private static boolean visionmod$animate() {
        return VisionAppearance.animations && CombatModule.ANIMATIONS.active();
    }

    @Unique
    private static float visionmod$smooth(float t) {
        t = EffectMath.unit(t);
        return t * t * (3 - 2 * t);
    }

    // Only the two interpolated display fractions change. Tick counters, attack
    // strength, selected slot, active hand and use-item duration stay vanilla.
    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), argsOnly = true, ordinal = 2, require = 1)
    private float visionmod$swingProgress(float progress) {
        return visionmod$animate() ? visionmod$smooth(progress) : progress;
    }

    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), argsOnly = true, ordinal = 3, require = 1)
    private float visionmod$equipProgress(float progress) {
        if (!visionmod$animate() || progress <= 0 || progress >= 1) return progress;
        return visionmod$smooth(progress);
    }

    @Inject(method = "applyEatTransform", at = @At("HEAD"), cancellable = true, require = 1)
    private void visionmod$consume(PoseStack pose, float partial, HumanoidArm arm, ItemStack stack,
                                   Player player, CallbackInfo ci) {
        if (!visionmod$animate()) return;
        float duration = stack.getUseDuration(player);
        if (duration <= 0) return;
        float left = player.getUseItemRemainingTicks() + 1 - partial;
        float elapsed = duration - left;
        float ramp = Math.min(5f, duration * .3f);
        float lift = visionmod$smooth(elapsed / ramp) * visionmod$smooth(left / ramp);
        float side = arm == HumanoidArm.RIGHT ? 1f : -1f;
        boolean drink = stack.getUseAnimation() == ItemUseAnimation.DRINK;
        float bob = .5f - .5f * Mth.cos(elapsed * (drink ? .85f : 1.57f));
        pose.translate(side * .6f * lift, (-.5f + bob * (drink ? .026f : .07f)) * lift, 0);
        pose.mulPose(Axis.YP.rotationDegrees(side * 90f * lift));
        pose.mulPose(Axis.XP.rotationDegrees((drink ? 18f : 10f) * lift));
        pose.mulPose(Axis.ZP.rotationDegrees(side * (28f + 4f * bob) * lift));
        ci.cancel();
    }

    @Inject(method = "renderArmWithItem", at = @At(value = "INVOKE",
        target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0,
        shift = At.Shift.AFTER), require = 1)
    private void visionmod$bowDraw(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
            float swing, ItemStack stack, float equip, PoseStack pose, SubmitNodeCollector queue, int light, CallbackInfo ci) {
        if (!visionmod$animate() || !player.isUsingItem() || player.getUsedItemHand() != hand
                || stack.getUseAnimation() != ItemUseAnimation.BOW || !ItemStack.isSameItem(stack, player.getUseItem())) return;
        float ticks = player.getTicksUsingItem() + partial - 1;
        float draw = visionmod$smooth(ticks / 20f);
        float side = (player.getMainArm() == HumanoidArm.RIGHT) == (hand == InteractionHand.MAIN_HAND) ? 1f : -1f;
        // Settle into aim at full draw. No camera movement or arrow trajectory changes.
        float arc = Mth.sin(draw * (float) Math.PI);
        pose.translate(side * .035f * arc, .025f * arc, .055f * draw);
        pose.mulPose(Axis.ZP.rotationDegrees(side * 7f * arc));
    }

    @Inject(
        method = "applyItemArmAttackTransform(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/entity/HumanoidArm;F)V",
        at = @At("HEAD"), require = 1)
    private void visionmod$customSwing(PoseStack pose, HumanoidArm arm, float progress,
        CallbackInfo ci) {
        if (!VisionMotionEffects.enabled(0) || !VisionAppearance.animations) return;
        float amount = Mth.sin(EffectMath.ease(progress) * (float)Math.PI);
        float side = arm == HumanoidArm.RIGHT ? 1.0f : -1.0f;
        pose.translate(side * amount * 0.07f, -amount * .035f, -amount * .12f);
        pose.mulPose(Axis.ZP.rotationDegrees(side * amount * 18.0f));
        pose.mulPose(Axis.XP.rotationDegrees(-amount * 8.0f));
    }
}
