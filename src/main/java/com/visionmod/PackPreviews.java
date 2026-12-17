package com.visionmod;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import static com.visionmod.VisionPacks.Slot;

/** Preview the real PNG, using the first frame of an animated texture. Only the visible page owns GPU textures. */
final class PackPreviews implements AutoCloseable {
    private final List<Identifier> textures=new ArrayList<>();

    record Image(Identifier id,int width,int height) {
        void draw(GuiGraphics g,int cx,int cy,int size){
            int edge=Math.min(width,height);
            g.blit(RenderPipelines.GUI_TEXTURED,id,cx-size/2,cy-size/2,0,0,size,size,edge,edge,width,height);
        }
    }

    private Image upload(byte[] png)throws IOException{
        if(png==null||png.length<24)return null;
        ByteBuffer b=ByteBuffer.wrap(png);
        int width=b.getInt(16),height=b.getInt(20);
        if(b.getLong()!=0x89504e470d0a1a0aL||width<=0||width>1024||height<=0||height>4096||(long)width*height>1048576)return null;
        var pixels=NativeImage.read(png);
        var id=Identifier.fromNamespaceAndPath("visionmod","pack_preview/"+textures.size());
        var texture=new DynamicTexture(()->"Vision resource pack",pixels);
        Minecraft.getInstance().getTextureManager().register(id,texture);
        textures.add(id);
        return new Image(id,width,height);
    }

    Image embedded(String source,Slot slot){
        try{return upload(VisionPacks.builtin(source).get(slot.files.getFirst()));}
        catch(IOException e){return null;}
    }
    Image external(Pack pack,Slot slot){
        try(var resources=pack.open()){
            if(slot!=null){
                Image image=first(resources,slot);
                if(slot==Slot.MACE&&image==null&&resources.getResource(PackType.CLIENT_RESOURCES,VisionPacks.MACE_ITEM)!=null)
                    return upload(VisionPacks.readFile(resources.getRootResource("pack.png"),1<<20));
                return image;
            }
            Image icon=upload(VisionPacks.readFile(resources.getRootResource("pack.png"),1<<20));
            if(icon!=null)return icon;
            for(var key:Slot.values()){
                var image=first(resources,key);
                if(image!=null)return image;
            }
        }catch(IOException|RuntimeException ignored){}
        return null;
    }
    private Image first(PackResources resources,Slot slot)throws IOException{
        for(var id:slot.files){
            var input=resources.getResource(PackType.CLIENT_RESOURCES,id);
            if(input!=null)return upload(VisionPacks.readFile(input,2<<20));
        }
        return null;
    }
    @Override public void close(){
        var manager=Minecraft.getInstance().getTextureManager();
        textures.forEach(manager::release);
        textures.clear();
    }
}
