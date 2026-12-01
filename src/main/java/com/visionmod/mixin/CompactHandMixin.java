package com.visionmod.mixin;

import com.visionmod.VisionAppearance;
import com.visionmod.VisionExtras;
import com.visionmod.VisionModClient;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.tags.ItemTags;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Apply both local transforms inside the vanilla per-hand pose scope. */
@Mixin(ItemInHandRenderer.class)
public abstract class CompactHandMixin {
    private static boolean shouldShrink(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (VisionExtras.smallSword && stack.is(ItemTags.SWORDS)) return true;
        if (VisionExtras.smallShield && stack.getItem() instanceof ShieldItem) return true;
        return VisionExtras.smallTotem && stack.is(Items.TOTEM_OF_UNDYING);
    }

    @Inject(method = "renderArmWithItem", at = @At(value = "INVOKE",
        target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0,
        shift = At.Shift.AFTER), require = 1)
    private void visionmod$positionHand(AbstractClientPlayer player, float partial, float pitch,
            InteractionHand hand, float swing, ItemStack stack, float equip, PoseStack pose,
            SubmitNodeCollector queue, int light, CallbackInfo ci) {
        if (!VisionModClient.enabled) return;
        (hand == InteractionHand.MAIN_HAND ? VisionAppearance.mainHand : VisionAppearance.offHand).apply(pose);
        if (shouldShrink(stack)) {
            pose.translate(0.0f, -0.10f, 0.0f);
            float scale = VisionAppearance.handScale;
            pose.scale(scale, scale, scale);
        }
    }
}
