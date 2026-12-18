package com.visionmod;

import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.*;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;

import static com.visionmod.VisionPacks.Slot;
import static net.minecraft.server.packs.PackType.CLIENT_RESOURCES;

/** Isolated player equipment and container resources. Defer opening images to Minecraft. */
final class PackSections extends AbstractPackResources {
    private static final Pattern ARMOR = Pattern.compile(
        "textures/(?:entity/equipment/humanoid(?:_leggings)?/[a-z0-9_]+|item/(?:diamond|netherite|iron|chainmail|golden|copper|leather|turtle)_(?:helmet|chestplate|leggings|boots)(?:_overlay)?)\\.png(?:\\.mcmeta)?");
    private static final Pattern LEGACY = Pattern.compile(
        "textures/models/armor/(diamond|netherite|iron|chainmail|gold|copper|leather|turtle)_layer_([12])(_overlay)?(\\.png(?:\\.mcmeta)?)");

    static boolean accepts(Slot slot,Identifier id){
        if(!"minecraft".equals(id.getNamespace()))return false;
        String p=id.getPath();
        if(!(p.endsWith(".png")||p.endsWith(".png.mcmeta")))return false;
        if(slot==Slot.ARMOR)return ARMOR.matcher(p).matches();
        return slot==Slot.INVENTORY&&(p.startsWith("textures/gui/container/")||
            p.startsWith("textures/gui/sprites/container/")||p.startsWith("textures/gui/sprites/recipe_book/")||
            p.startsWith("textures/gui/sprites/hud/hotbar")||p.startsWith("textures/gui/sprites/hud/slot_"));
    }
    private static Identifier modern(Identifier id){
        var m=LEGACY.matcher(id.getPath());
        if(!m.matches())return null;
        return Identifier.withDefaultNamespace("textures/entity/equipment/humanoid"+(m.group(2).equals("2")?"_leggings":"")+
            "/"+(m.group(1).equals("turtle")?"turtle_scute":m.group(1))+(m.group(3)==null?"":"_overlay")+m.group(4));
    }

    // A whole base pack may only have pre-1.21.2 armor sheets. Supply the
    // missing modern paths too, so selecting that base in the armor tab
    // matches the preview even when no separate armor override is stored.
    static void supplyLegacyArmor(PackResources base,Map<Identifier,byte[]> assets){
        base.listResources(CLIENT_RESOURCES,"minecraft","textures/models/armor",(id,input)->{
            var dest=modern(id);
            if(dest==null||base.getResource(CLIENT_RESOURCES,dest)!=null)return;
            try{
                var bytes=VisionPacks.readFile(input,dest.getPath().endsWith(".mcmeta")?64<<10:4<<20);
                if(bytes!=null)assets.putIfAbsent(dest,bytes);
            }catch(java.io.IOException ignored){
                // An unreadable optional legacy sheet should not block the rest of the pack.
            }
        });
    }

    private final PackResources pack;
    final Map<Identifier,IoSupplier<InputStream>> files=new HashMap<>();
    PackSections(PackResources pack,Slot slot){
        super(new PackLocationInfo("visionmod:"+slot.name().toLowerCase(java.util.Locale.ROOT),
            Component.literal("Vision · "+slot.title),PackSource.BUILT_IN,Optional.empty()));
        this.pack=pack;
        try{
            var dirs=slot==Slot.ARMOR?List.of("textures/entity/equipment","textures/item"):List.of("textures/gui");
            for(var dir:dirs)pack.listResources(CLIENT_RESOURCES,"minecraft",dir,(id,input)->{
                if(accepts(slot,id))files.put(id,input);
            });
            if(slot==Slot.ARMOR)pack.listResources(CLIENT_RESOURCES,"minecraft","textures/models/armor",(id,input)->{
                var converted=modern(id);
                if(converted!=null)files.putIfAbsent(converted,input);
            });
        }catch(RuntimeException ex){pack.close();throw ex;}
    }
    public Set<String> getNamespaces(PackType type){return type==CLIENT_RESOURCES?Set.of("minecraft"):Set.of();}
    public IoSupplier<InputStream> getRootResource(String... elements){return null;}
    public IoSupplier<InputStream> getResource(PackType type,Identifier id){return type==CLIENT_RESOURCES?files.get(id):null;}
    public void listResources(PackType type,String namespace,String path,PackResources.ResourceOutput output){
        if(type!=CLIENT_RESOURCES||!"minecraft".equals(namespace))return;
        String prefix=path.isEmpty()?"":path+"/";
        files.forEach((id,input)->{if(id.getPath().startsWith(prefix))output.accept(id,input);});
    }
    public void close(){pack.close();}
}
