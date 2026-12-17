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
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import org.joml.Matrix3x2f;
import static com.visionmod.VisionPacks.Slot;

/** Preview the real PNG, using the first frame of an animated texture. Only the visible page owns GPU textures. */
final class PackPreviews implements AutoCloseable {
    private final List<Identifier> textures=new ArrayList<>();

    record Image(Identifier id,int width,int height) {
        void draw(GuiGraphics g,int cx,int cy,int size){
            int edge=Math.min(width,height);
            g.blit(RenderPipelines.GUI_TEXTURED,id,cx-size/2,cy-size/2,0,0,size,size,edge,edge,width,height);
        }
        void cube(GuiGraphics g,int cx,int cy,int r){
            // Project the same face onto the top, left and right sides with fixed lighting.
            face(g,cx,cy-r,r,r*.5f,-r,r*.5f,0xFFFFFFFF);
            face(g,cx-r,cy-r*.5f,r,r*.5f,0,r,0xFFDEDEDE);
            face(g,cx,cy,r,-r*.5f,0,r,0xFFACACAC);
        }
        private void face(GuiGraphics g,float x,float y,float ux,float uy,float vx,float vy,int tint){
            var pose=g.pose();
            pose.pushMatrix();
            pose.mul(new Matrix3x2f(ux,uy,vx,vy,x,y));
            int edge=Math.min(width,height);
            g.blit(RenderPipelines.GUI_TEXTURED,id,0,0,0,0,1,1,edge,edge,width,height,tint);
            pose.popMatrix();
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

    private static final List<String> ALTERNATES=List.of("sand","obsidian","diamond_ore","gold_ore","iron_ore",
        "coal_ore","diamond_block","emerald_block","gold_block","iron_block","stone_bricks","gravel");

    List<Image> blocks(String key,Pack pack,String base){
        var images=new LinkedHashMap<Identifier,Image>();
        var candidates=new LinkedHashSet<>(Slot.BLOCKS.files);
        try(PackResources external=pack==null?null:pack.open()){
            if(external!=null){
                for(String name:ALTERNATES)candidates.add(Identifier.withDefaultNamespace("textures/block/"+name+".png"));
            }
            for(var id:candidates){
                Image image=sample(key,external,id);
                if(image!=null)images.put(id,image);
                if(images.size()==4)break;
            }
            if(external!=null&&images.size()<4){
                external.listResources(PackType.CLIENT_RESOURCES,"minecraft","textures/block",(id,input)->{
                    if(images.size()==4||!id.getPath().endsWith(".png")||candidates.size()>=64||!candidates.add(id))return;
                    Image image=sample(key,external,id);
                    if(image!=null)images.put(id,image);
                });
            }
        }catch(RuntimeException ignored){return List.of();}
        // A small local pack may replace fewer than four blocks. Show the remaining examples from its base.
        if(!images.isEmpty()&&images.size()<4){
            var mc=Minecraft.getInstance();
            Pack parent=VisionPacks.local(mc.getResourcePackRepository(),base);
            try(PackResources resources=parent==null?null:parent.open()){
                for(var id:Slot.BLOCKS.files){
                    if(images.size()==4)break;
                    if(images.containsKey(id))continue;
                    Image image=sample(base,resources,id);
                    if(image==null)image=sample("",mc.getVanillaPackResources(),id);
                    if(image!=null)images.put(id,image);
                }
            }catch(RuntimeException ignored){}
        }
        return List.copyOf(images.values());
    }
    private Image sample(String key,PackResources pack,Identifier id){
        try{
            return upload(pack==null?VisionPacks.builtin(key).get(id):
                VisionPacks.readFile(pack.getResource(PackType.CLIENT_RESOURCES,id),2<<20));
        }catch(IOException|RuntimeException ignored){return null;}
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
