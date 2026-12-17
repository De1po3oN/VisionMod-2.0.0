package com.visionmod;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.*;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipInputStream;

import static net.minecraft.server.packs.PackType.CLIENT_RESOURCES;

/** A client-only layer above the user's normal packs and below server packs. */
public final class VisionPacks {
    static final List<String> STYLES=List.of("Aurora","Sakura","Ember","Abyss","Jade",
        "Solar","Glacier","Amethyst","Eclipse","Mirage");
    private static final Path FILE=FabricLoader.getInstance().getConfigDir().resolve("visionmod/packs.properties");
    private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger("VisionPacks");
    private static final Map<String,Map<Identifier,byte[]>> builtins=new HashMap<>();
    static final Selection EMPTY=new Selection("",Map.of());
    static Selection current=read();
    static String error="";
    private static boolean installed;

    enum Slot {
        SWORD("Мечи",tools("sword")), MACE("Булава","item/mace"), AXE("Топоры",tools("axe")),
        PICK("Кирки",tools("pickaxe")),
        DIRT("Земля","block/dirt"), PLANKS("Доски",woods(false)), LOGS("Брёвна",woods(true)),
        STONE("Камень","block/stone"), GRASS("Дёрн","block/grass_block_side","block/grass_block_side_overlay","block/grass_block_top"),
        COBBLE("Булыжник","block/cobblestone"), BRICKS("Кирпичи","block/stone_bricks"), SAND("Песок","block/sand"),
        PEARL("Перл","item/ender_pearl"), WIND("Заряд ветра","item/wind_charge"),
        TOTEM("Тотем","item/totem_of_undying"), APPLE("Яблоко","item/golden_apple"), CRYSTAL("Кристалл","item/end_crystal");

        final String title;
        final List<Identifier> files;
        Slot(String title,String... names){
            this.title=title;
            files=Arrays.stream(names).map(n->Identifier.withDefaultNamespace("textures/"+n+".png")).toList();
        }
        static String[] tools(String tool){
            return Arrays.stream("diamond netherite iron golden copper stone wooden".split(" "))
                .map(m->"item/"+m+"_"+tool).toArray(String[]::new);
        }
        static String[] woods(boolean logs){
            List<String> names=new ArrayList<>();
            for(String wood:"oak spruce birch jungle acacia dark_oak cherry mangrove pale_oak crimson warped bamboo".split(" ")){
                String suffix=switch(wood){case "crimson","warped"->"_stem";case "bamboo"->"_block";default->"_log";};
                String name="block/"+wood+(logs?suffix:"_planks");
                names.add(name);
                if(logs)names.add(name+"_top");
            }
            return names.toArray(String[]::new);
        }
    }

    record Selection(String base,Map<Slot,String> overrides){
        Selection{overrides=Map.copyOf(overrides);}
        String forSlot(Slot slot){return slot==null?base:overrides.getOrDefault(slot,base);}
        Selection select(Slot slot,String name){
            if(slot==null)return new Selection(name,Map.of());
            Map<Slot,String> next=new EnumMap<>(Slot.class);
            next.putAll(overrides);
            if(name.isEmpty()||base.equals(name))next.remove(slot);else next.put(slot,name);
            return new Selection(base,next);
        }
    }

    private static String source(String s){
        return s!=null&&(STYLES.contains(s)||s.startsWith("file/"))?s:"";
    }
    static Selection read(){
        Properties p=new Properties();
        if(Files.isRegularFile(FILE)){
            try(var in=Files.newInputStream(FILE)){p.load(in);}
            catch(IOException|IllegalArgumentException ex){LOG.warn("Cannot read pack choices",ex);return EMPTY;}
        }
        Selection result=new Selection(source(p.getProperty("base")),Map.of());
        for(var slot:Slot.values())result=result.select(slot,source(p.getProperty(slot.name())));
        return result;
    }
    static boolean save(Selection selection){
        Properties p=new Properties();
        p.setProperty("base",selection.base);
        selection.overrides.forEach((slot,id)->p.setProperty(slot.name(),id));
        try{
            Files.createDirectories(FILE.getParent());
            Path tmp=FILE.resolveSibling("packs.properties.tmp");
            try(var out=Files.newOutputStream(tmp)){p.store(out,"Vision resource packs");}
            Files.move(tmp,FILE,StandardCopyOption.REPLACE_EXISTING);
            current=selection;
            error="";
            return true;
        }catch(IOException ex){LOG.warn("Cannot save pack choices",ex);error="Не удалось сохранить выбор";return false;}
    }
    static String label(String key){
        if(key.isEmpty())return "Minecraft";
        if(!key.startsWith("file/"))return key;
        for(var pack:PackLibrary.catalog())if(pack.id().equals(key))return pack.name();
        return key.substring(5).replaceFirst("(?i)\\.zip$","").replaceAll("§.","");
    }

    static Map<Identifier,byte[]> builtin(String name){
        if(!STYLES.contains(name))return Map.of();
        return builtins.computeIfAbsent(name,key->{
            Map<Identifier,byte[]> data=new HashMap<>();
            String path="/visionmod/packs/"+key+".zip",prefix="assets/minecraft/";
            try(var zip=new ZipInputStream(Objects.requireNonNull(VisionPacks.class.getResourceAsStream(path)))){
                for(var entry=zip.getNextEntry();entry!=null;entry=zip.getNextEntry()){
                    if(entry.getName().startsWith(prefix+"textures/"))
                        data.put(Identifier.withDefaultNamespace(entry.getName().substring(prefix.length())),zip.readAllBytes());
                }
            }catch(IOException ex){LOG.warn("Invalid bundled pack {}",key,ex);}
            return Map.copyOf(data);
        });
    }

    static Pack local(PackRepository repo,String id){
        return id.startsWith("file/")?repo.getPack(id):null;
    }
    static byte[] readFile(IoSupplier<InputStream> input,int limit) throws IOException {
        if(input==null)return null;
        try(var stream=input.get()){
            byte[] data=stream.readNBytes(limit+1);
            return data.length>limit?null:data;
        }
    }
    static final Identifier MACE_ITEM=Identifier.withDefaultNamespace("items/mace.json");

    // A held 3D mace can have a separate inventory sprite and models for enchantments.
    // Keep the dependencies of the supported models together when switching only the mace.
    private static void mace(TextureLayer overlay,PackResources external)throws IOException{
        PackResources vanilla=net.minecraft.client.Minecraft.getInstance().getVanillaPackResources();
        boolean custom=external!=null&&external.getResource(CLIENT_RESOURCES,MACE_ITEM)!=null;
        for(String path:List.of("items/mace.json","models/item/mace.json","models/item/handheld_mace.json")){
            var id=Identifier.withDefaultNamespace(path);
            var input=custom?external.getResource(CLIENT_RESOURCES,id):null;
            if(input==null)input=vanilla.getResource(CLIENT_RESOURCES,id);
            byte[] data=readFile(input,1<<20);
            if(data!=null)overlay.images.put(id,data);
        }
        if(!custom)return;
        for(String name:List.of("mace_spike","mace_in_hand","mace_fusion_2d","breach","density","wind_burst_overlay")){
            for(String path:List.of("models/item/"+name+".json","textures/item/"+name+".png","textures/item/"+name+".png.mcmeta")){
                var id=Identifier.withDefaultNamespace(path);
                byte[] data=readFile(external.getResource(CLIENT_RESOURCES,id),2<<20);
                if(data!=null)overlay.images.put(id,data);
            }
        }
    }

    private static void layer(PackRepository repo,Selection selection,List<PackResources> result)throws IOException{
        var overlay=new TextureLayer();
        var base=local(repo,selection.base);
        if(base!=null&&base.getCompatibility().isCompatible()){
            // If already enabled in vanilla, keep only one instance and retain its settings.
            var existing=result.stream().filter(p->p.packId().equals(base.getId())).findFirst().orElse(null);
            if(existing!=null)result.remove(existing);
            result.add(existing!=null?existing:base.open());
        }else overlay.images.putAll(builtin(selection.base));
        for(var name:new HashSet<>(selection.overrides.values())){
            Pack local=local(repo,name);
            try(PackResources external=local!=null?local.open():null){
                var art=builtin(name);
                for(var change:selection.overrides.entrySet()){
                    if(!name.equals(change.getValue())||(external==null&&art.isEmpty()))continue;
                    if(change.getKey()==Slot.MACE)mace(overlay,external);
                    for(var id:change.getKey().files){
                        byte[] image=external==null?art.get(id):readFile(external.getResource(CLIENT_RESOURCES,id),4<<20);
                        if(image==null)continue;
                        var meta=id.withSuffix(".mcmeta");
                        overlay.images.put(id,image);
                        overlay.images.remove(meta);
                        if(external!=null){
                            byte[] animation=readFile(external.getResource(CLIENT_RESOURCES,meta),64<<10);
                            if(animation!=null)overlay.images.put(meta,animation);
                        }
                    }
                }
            }
        }
        if(!overlay.images.isEmpty())result.add(overlay);
    }

    public static List<PackResources> open(PackRepository repository,List<PackResources> packs){
        installed=false;
        if(current.equals(EMPTY))return packs;
        List<PackResources> result=new ArrayList<>(packs);
        List<PackResources> server=result.stream().filter(p->p.location().source()==PackSource.SERVER).toList();
        result.removeAll(server);
        try{
            layer(repository,current,result);
            result.addAll(server);
            installed=true;
            return result;
        }catch(IOException|RuntimeException ex){
            for(var pack:result)if(!packs.contains(pack))pack.close();
            LOG.warn("Skipping unavailable Vision pack",ex);
            error="Не удалось открыть РП";
            return packs;
        }
    }
    public static void onLoadFailure(){
        if(!installed)return;
        installed=false;
        save(EMPTY);
        current=EMPTY;
        error="Ошибка загрузки. Выбор сброшен";
    }
    private static final class TextureLayer extends AbstractPackResources {
        final Map<Identifier,byte[]> images=new HashMap<>();
        TextureLayer(){
            super(new PackLocationInfo("visionmod:mix",Component.literal("Vision · Ресурспаки"),PackSource.BUILT_IN,Optional.empty()));
        }
        public Set<String> getNamespaces(PackType type){return type==CLIENT_RESOURCES?Set.of("minecraft"):Set.of();}
        public IoSupplier<InputStream> getRootResource(String... elements){return null;}
        public IoSupplier<InputStream> getResource(PackType type,Identifier id){
            byte[] data=type==CLIENT_RESOURCES?images.get(id):null;
            return data==null?null:()->new ByteArrayInputStream(data);
        }
        public void listResources(PackType type,String namespace,String path,PackResources.ResourceOutput output){
            if(type!=CLIENT_RESOURCES||!"minecraft".equals(namespace))return;
            String prefix=path.isEmpty()?"":path+"/";
            images.forEach((id,data)->{
                if(id.getPath().startsWith(prefix))output.accept(id,()->new ByteArrayInputStream(data));
            });
        }
        public void close(){}
    }
}
