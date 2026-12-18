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
        void region(GuiGraphics g,int x,int y,int w,int h,int u,int v,int tw,int th,int gridW,int gridH){
            g.blit(RenderPipelines.GUI_TEXTURED,id,x,y,u,v,w,h,tw,th,gridW,gridH);
        }
        void part(GuiGraphics g,int x,int y,int w,int h,int u,int v,int tw,int th){
            region(g,x,y,w,h,u,v,tw,th,64,32);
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

    // Inventory art shares a 256-unit canvas with unused areas and progress bars.
    // Sample only the actual window, and show the hotbar separately.
    record Preview(Image panel,Image bar,List<Suit> suits,boolean available){
        void drawInventory(GuiGraphics g,int cx,int cy,int w,int h){
            int bh=bar==null||h<32&&panel!=null?0:Math.min(w*22/182,h/4);
            int ph=Math.max(1,Math.min(w*166/176,h-(bh>0?bh+2:0)));
            int top=cy-(ph+bh)/2;
            if(panel!=null)panel.region(g,cx-ph*88/166,top,ph*176/166,ph,0,0,176,166,256,256);
            if(bh>0)bar.region(g,cx-bh*91/22,panel!=null?top+ph+2:cy-bh/2,bh*182/22,bh,0,0,182,22,182,22);
        }
        void drawArmor(GuiGraphics g,int cx,int cy,int w,int h){
            if(suits.isEmpty()){
                if(panel!=null)panel.draw(g,cx,cy,Math.min(w,h));
                return;
            }
            int n=suits.size(),step=Math.min(w/n,h*2/3);
            for(int i=0;i<n;i++)suits.get(i).draw(g,cx+(2*i-n+1)*step/2,cy,Math.min(h,step*17/10));
        }
    }

    /** Assemble a small front view from the same armor sheets Minecraft equips. */
    record Suit(Image body,Image legs){
        void draw(GuiGraphics g,int cx,int cy,int size){
            g.pose().pushMatrix();
            g.pose().translate(cx,cy);
            g.pose().scale(size/36f,size/36f);
            // A neutral mannequin keeps open helmets and separated cuffs readable.
            g.fill(-4,-15,4,-7,0xff121525);
            g.fill(-3,-12,-1,-11,0xff9fa9c8);
            g.fill(1,-12,3,-11,0xff9fa9c8);
            g.fill(-4,-7,4,5,0xff373d55);
            g.fill(-9,-6,-5,5,0xff363d53);
            g.fill(5,-6,9,5,0xff363d53);
            g.fill(-4,5,0,16,0xff34394c);
            g.fill(0,5,4,16,0xff292f45);
            if(legs!=null){
                legs.part(g,-4,3,4,13,4,20,4,12);
                legs.part(g,0,3,4,13,4,20,4,12);
            }
            if(body!=null){
                body.part(g,-5,-17,10,10,8,8,8,8);
                body.part(g,-5,-7,10,13,20,20,8,12);
                body.part(g,-10,-7,5,13,44,20,4,12);
                body.part(g,5,-7,5,13,44,20,4,12);
                body.part(g,-5,10,5,7,4,26,4,6);
                body.part(g,0,10,5,7,4,26,4,6);
            }
            g.pose().popMatrix();
        }
    }

    private static Identifier texture(String name){return Identifier.withDefaultNamespace("textures/"+name+".png");}

    Preview section(String key,Pack pack,Slot slot){
        if(slot==Slot.MACE&&pack!=null){
            try(var source=pack.open()){
                boolean present=MaceModels.available(source);
                try{return new Preview(upload(MaceModels.preview(source)),null,List.of(),present);}
                catch(IOException|RuntimeException e){return new Preview(null,null,List.of(),present);}
            }catch(RuntimeException ignored){return new Preview(null,null,List.of(),false);}
        }
        try(var section=pack==null?null:new PackSections(pack.open(),slot)){
            boolean present=section==null?VisionPacks.STYLES.contains(key):
                section.files.keySet().stream().anyMatch(id->id.getPath().endsWith(".png"));
            if(slot==Slot.INVENTORY){
                Image panel=sample(key,section,slot.files.get(0));
                if(panel==null)panel=sample(key,section,slot.files.get(1));
                if(panel==null)panel=sample(key,section,texture("gui/container/crafting_table"));
                return new Preview(panel,sample(key,section,slot.files.get(2)),List.of(),present);
            }
            var suits=new ArrayList<Suit>();
            for(var material:List.of("diamond","netherite","iron","gold","copper","chainmail","leather")){
                var body=sample(key,section,texture("entity/equipment/humanoid/"+material));
                var legs=sample(key,section,texture("entity/equipment/humanoid_leggings/"+material));
                if(body!=null || legs!=null)suits.add(new Suit(body,legs));
                if(suits.size()==2)break;
            }
            Image icon=null;
            if(suits.isEmpty()&&section!=null){
                for(var id:section.files.keySet()){
                    if(!id.getPath().startsWith("textures/item/")||!id.getPath().endsWith(".png"))continue;
                    icon=sample(key,section,id);
                    if(icon!=null)break;
                }
            }
            return new Preview(icon,null,suits,present);
        }catch(RuntimeException ignored){return new Preview(null,null,List.of(),false);}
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
            if(slot!=null)return first(resources,slot);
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
