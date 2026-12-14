package com.visionmod;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.lwjgl.system.MemoryStack;
import java.util.OptionalInt;

/** Rotational motion blur using only the current world frame. No previous colour history. */
public final class VisionCameraBlur {
    private VisionCameraBlur(){}
    private static final RenderPipeline PASS=RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
        .withLocation(Identifier.fromNamespaceAndPath("visionmod","pipeline/camera_blur"))
        .withVertexShader("core/screenquad")
        .withFragmentShader(Identifier.fromNamespaceAndPath("visionmod","core/camera_blur"))
        .withSampler("Scene").withUniform("Shutter",UniformType.UNIFORM_BUFFER).build();
    private static final Quaternionf previous=new Quaternionf(),delta=new Quaternionf();
    private static TextureTarget copy;
    private static GpuBuffer uniforms;
    private static long lastTime;
    private static int lastCamera;
    private static CameraType lastView;
    private static Vec3 lastPosition;
    private static boolean suspended;
    private static long passes;
    static long passes(){return passes;}
    static boolean suspended(){return suspended;}
    static void reset(){
        close();
        suspended=false;
    }
    public static void close(){
        lastTime=0;
        if(copy!=null){copy.destroyBuffers();copy=null;}
        if(uniforms!=null){uniforms.close();uniforms=null;}
    }
    public static void render(Minecraft mc,Camera camera,float fov){
        if(!VisionModClient.enabled || !VisionAdvanced.cameraBlur || suspended){
            close();return;
        }
        if(mc.screen!=null || mc.getOverlay()!=null || mc.isPaused() || mc.level==null ||
            !camera.isInitialized() || camera.entity()==null || !Float.isFinite(fov) || fov<=0 || fov>=179){
            lastTime=0;return;
        }
        long now=System.nanoTime();
        long elapsed=now-lastTime;
        var view=mc.options.getCameraType();
        var orientation=camera.rotation();
        boolean discontinuity=lastTime==0 || elapsed<=0 || elapsed>250_000_000L || view!=lastView ||
            lastCamera!=camera.entity().getId() || lastPosition.distanceToSqr(camera.position())>64;
        delta.set(previous).conjugate().mul(orientation).normalize();
        previous.set(orientation);
        lastTime=now;lastView=view;lastCamera=camera.entity().getId();lastPosition=camera.position();
        // Ignore tiny interpolation noise and camera cuts over 45 degrees.
        float sin2=delta.x*delta.x+delta.y*delta.y+delta.z*delta.z;
        if(discontinuity || !(sin2>1e-9f && sin2<.146447f))return;
        float shutterMs=switch(VisionAdvanced.blurStrength){case 0->4f;case 2->14f;default->8f;};
        float shutter=shutterMs/Math.max(1f,elapsed*.000001f);
        try{apply(mc,(float)Math.tan(Math.toRadians(fov)*.5),shutter);}
        catch(RuntimeException error){
            suspended=true;
            close();
            System.err.println("[VisionMod] Camera blur unavailable: "+error);
        }
    }
    private static void apply(Minecraft mc,float tanHalfFov,float shutter){
        var target=mc.getMainRenderTarget();
        int w=target.width,h=target.height;
        if(w<=0 || h<=0 || target.getColorTexture()==null)return;
        var device=RenderSystem.getDevice();
        if(copy==null){
            if(!device.precompilePipeline(PASS).isValid())throw new IllegalStateException("Invalid camera blur pipeline");
            copy=new TextureTarget("Vision camera colour",w,h,false);
            uniforms=device.createBuffer(()->"Vision shutter",GpuBuffer.USAGE_UNIFORM|GpuBuffer.USAGE_COPY_DST,32);
        }else if(copy.width!=w || copy.height!=h)copy.resize(w,h);
        var encoder=device.createCommandEncoder();
        try(var stack=MemoryStack.stackPush()){
            var data=stack.malloc(32);
            data.putFloat(delta.x).putFloat(delta.y).putFloat(delta.z).putFloat(delta.w);
            data.putFloat(tanHalfFov*w/h).putFloat(tanHalfFov).putFloat(shutter).putFloat(Math.min(24,h*.025f)).flip();
            encoder.writeToBuffer(uniforms.slice(),data);
        }
        encoder.copyTextureToTexture(target.getColorTexture(),copy.getColorTexture(),0,0,0,0,0,w,h);
        try(var pass=encoder.createRenderPass(()->"Vision camera blur",target.getColorTextureView(),OptionalInt.empty())){
            pass.setPipeline(PASS);
            pass.bindTexture("Scene",copy.getColorTextureView(),RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            pass.setUniform("Shutter",uniforms);
            pass.draw(0,3);
        }
        passes++;
    }
}
