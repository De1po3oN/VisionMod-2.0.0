package com.visionmod.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.visionmod.VisionExtras;
import com.visionmod.VisionModClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Only the first-person overlay changes. Vanilla still animates the active pack's sprites. */
@Mixin(ScreenEffectRenderer.class)
public abstract class LowFireMixin {
    @Inject(method = "renderFire", at = @At(value = "INVOKE",
        target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER), require = 0)
    private static void visionmod$lowerFire(PoseStack pose, MultiBufferSource buffers,
                                            TextureAtlasSprite sprite, CallbackInfo ci) {
        if (!VisionModClient.enabled || !VisionExtras.lowFire) return;
        var mc = Minecraft.getInstance();
        var renderer = mc.gameRenderer;
        float fov = ((FireFovAccess)renderer).visionmod$fireFov(renderer.getMainCamera(),
            mc.getDeltaTracker().getGameTimeDeltaPartialTick(false), false);
        float halfHeight = (float)Math.tan(Math.toRadians(fov * .5));
        // Vanilla pushes a separate pose for each angled quad. Offset Y in proportion
        // to depth so perspective leaves both flames in the bottom ~4% of the view.
        pose.last().pose().m11(.07f * halfHeight).m21(.945f * halfHeight);
    }

    @ModifyArg(method = "renderFire", at = @At(value = "INVOKE",
        target = "Lcom/mojang/blaze3d/vertex/VertexConsumer;setColor(FFFF)Lcom/mojang/blaze3d/vertex/VertexConsumer;"),
        index = 3, require = 0)
    private static float visionmod$fadeFire(float alpha) {
        return VisionModClient.enabled && VisionExtras.lowFire ? alpha * .16f : alpha;
    }
}
