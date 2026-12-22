package com.visionmod;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.resources.Identifier;

public final class VisionPipelines {
    private VisionPipelines(){}
    private static RenderPipeline.Builder quad(String name,String shader, VertexFormat format){
        var program=Identifier.fromNamespaceAndPath("visionmod","core/"+shader);
        return RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath("visionmod","pipeline/"+name))
            .withVertexShader(program).withFragmentShader(program)
            .withUniform("DynamicTransforms",UniformType.UNIFORM_BUFFER)
            .withUniform("Projection",UniformType.UNIFORM_BUFFER)
            .withVertexFormat(format,VertexFormat.Mode.QUADS)
            .withBlend(BlendFunction.TRANSLUCENT);
    }
    static final RenderPipeline PANEL=quad("panel","panel",DefaultVertexFormat.POSITION_TEX_COLOR)
        .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).build();
    static final RenderPipeline KEY_GLASS=quad("key_glass","panel",DefaultVertexFormat.POSITION_TEX_COLOR)
        .withFragmentShader(Identifier.fromNamespaceAndPath("visionmod","core/key_glass"))
        .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).build();
    public static final RenderPipeline UI_TEXT=quad("ui_text","smooth_text",DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP)
        .withSampler("Sampler0").withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).build();
    public static final RenderPipeline WORLD_TEXT=quad("world_text","smooth_text",DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP)
        .withSampler("Sampler0").build();
}
