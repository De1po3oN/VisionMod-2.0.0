package com.visionmod.mixin;

import com.visionmod.VisionPipelines;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Only the mod's single-channel TrueType atlases use coverage reconstruction. */
@Mixin(GlyphRenderTypes.class)
public abstract class VisionTextMixin {
    @Inject(method="createForIntensityTexture",at=@At("RETURN"),cancellable=true)
    private static void visionmod$smoothText(Identifier atlas,CallbackInfoReturnable<GlyphRenderTypes> ci){
        if(!atlas.getNamespace().equals("visionmod"))return;
        var base=ci.getReturnValue();
        var setup=RenderSetup.builder(VisionPipelines.WORLD_TEXT).withTexture("Sampler0",atlas).createRenderSetup();
        var world=VisionRenderTypeAccess.visionmod$create("visionmod_text",setup);
        ci.setReturnValue(new GlyphRenderTypes(world,base.seeThrough(),base.polygonOffset(),VisionPipelines.UI_TEXT));
    }
}
