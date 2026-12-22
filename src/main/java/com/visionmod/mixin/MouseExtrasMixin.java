package com.visionmod.mixin;

import com.visionmod.VisionExtras;
import com.visionmod.VisionZoom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.input.MouseButtonEvent;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gameplay click counter. Inventory scrolling is handled by VisionFastScroller. */
@Mixin(MouseHandler.class)
public abstract class MouseExtrasMixin {
    @Inject(method = "onButton", at = @At("HEAD"), require = 0)
    private void visionmod$countClick(long window, MouseButtonInfo info, int action, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (action == GLFW.GLFW_PRESS && mc.screen == null && mc.player != null && mc.isSameThread()) {
            var click = new MouseButtonEvent(0, 0, info);
            VisionExtras.clicked(mc.options.keyAttack.matchesMouse(click), mc.options.keyUse.matchesMouse(click));
        }
    }

    // Vanilla already routed screen/overlay events here. Intercept gameplay
    // before wheel fractions can accumulate into a later hotbar switch.
    @Inject(method = "onScroll(JDD)V", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/ScrollWheelHandler;onMouseScroll(DD)Lorg/joml/Vector2i;"),
        cancellable = true)
    private void visionmod$wheelZoom(long window, double horizontal, double vertical, CallbackInfo ci) {
        if (VisionZoom.scroll(Minecraft.getInstance(), vertical)) ci.cancel();
    }
}
