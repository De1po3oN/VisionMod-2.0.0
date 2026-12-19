package com.visionmod.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.TextureFormat;
import com.visionmod.VisionPipelines;
import net.minecraft.client.gui.font.FontTexture;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.client.renderer.texture.AbstractTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Supplier;

@Mixin(FontTexture.class)
public abstract class VisionFontAtlasMixin extends AbstractTexture {
    @Inject(method = "<init>", at = @At("RETURN"), require = 0)
    private void visionmod$clearGlyphGutters(Supplier<String> label, GlyphRenderTypes types,
                                              boolean colored, CallbackInfo ci) {
        if (colored || types.guiPipeline() != VisionPipelines.UI_TEXT) return;
        GpuTexture atlas = getTexture();
        if (atlas.getFormat() != TextureFormat.RED8 || (atlas.usage() & GpuTexture.USAGE_COPY_DST) == 0) return;
        // Vanilla uploads only the glyphs. Our 3x3 filter also reads the one-texel
        // gutters, so initialize them once before the first glyph is stitched.
        try (NativeImage blank = new NativeImage(NativeImage.Format.LUMINANCE,
                atlas.getWidth(0), atlas.getHeight(0), true)) {
            RenderSystem.getDevice().createCommandEncoder().writeToTexture(atlas, blank);
        }
    }
}
