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
        // These are preview samples only. The layer applies the entire block texture directory.
        BLOCKS("Блоки","block/dirt","block/oak_planks","block/cobblestone","block/stone"),
        INVENTORY("Инвентарь","gui/container/inventory","gui/container/generic_54","gui/sprites/hud/hotbar"),
        ARMOR("Броня","entity/equipment/humanoid/diamond","entity/equipment/humanoid_leggings/diamond",
            "entity/equipment/humanoid/netherite","entity/equipment/humanoid_leggings/netherite"),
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
        return fromProperties(p);
    }
    static Selection fromProperties(Properties p){
        Selection result=new Selection(source(p.getProperty("base")),Map.of());
        for(var slot:Slot.values())result=result.select(slot,source(p.getProperty(slot.name())));
        // Old per-block choices can only be preserved as a set if all eight agree.
        if(!p.containsKey("BLOCKS")){
            String old=source(p.getProperty("DIRT"));
            if(!old.isEmpty()&&List.of("PLANKS","LOGS","STONE","GRASS","COBBLE","BRICKS","SAND")
                .stream().allMatch(key->old.equals(p.getProperty(key))))result=result.select(Slot.BLOCKS,old);
        }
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
                    if(!entry.isDirectory()&&entry.getName().startsWith(prefix))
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

    private static void builtinMace(TextureLayer layer,Map<Identifier,byte[]> art){
        art.forEach((id,bytes)->{
            if (id.equals(MACE_ITEM)||id.getPath().equals("models/item/vision_mace.json")||
                id.getPath().equals("textures/item/vision_mace.png")) layer.images.put(id,bytes);
        });
    }

    private static void loadMace(TextureLayer layer,PackResources pack){
        try{
            MaceModels.load(layer.images,pack);
        }catch(IOException|RuntimeException ex){
            // The import is atomic. Keep the underlying mace and unrelated selections.
            LOG.warn("Cannot import mace from {}",pack==null?"Minecraft":pack.packId(),ex);
            error="Не удалось загрузить модель булавы";
        }
    }

    private static void layer(PackRepository repo,Selection selection,List<PackResources> result)throws IOException{
        var overlay=new TextureLayer();
        var base=local(repo,selection.base);
        if(base!=null&&base.getCompatibility().isCompatible()){
            // If already enabled in vanilla, keep only one instance and retain its settings.
            var existing=result.stream().filter(p->p.packId().equals(base.getId())).findFirst().orElse(null);
            if(existing!=null)result.remove(existing);
            PackResources resources=existing!=null?existing:base.open();
            result.add(resources);
            PackSections.supplyLegacyArmor(resources,overlay.images);
            if(!selection.overrides.containsKey(Slot.MACE)&&MaceModels.available(resources))
                loadMace(overlay,resources);
        }else{
            var art=builtin(selection.base);
            if(!selection.overrides.containsKey(Slot.MACE)&&art.containsKey(MACE_ITEM))
                loadMace(overlay,null);
            overlay.images.putAll(art);
        }
        var items=new EnumMap<Slot,String>(Slot.class);
        items.putAll(selection.overrides);
        String blocks=items.remove(Slot.BLOCKS);
        var sections=new EnumMap<Slot,String>(Slot.class);
        for(var slot:List.of(Slot.INVENTORY,Slot.ARMOR)){
            String name=items.remove(slot);
            if(name==null)continue;
            if(local(repo,name)!=null)sections.put(slot,name);
            else builtin(name).forEach((id,bytes)->{
                if(PackSections.accepts(slot,id))overlay.images.put(id,bytes);
            });
        }
        for(var name:new HashSet<>(items.values())){
            Pack local=local(repo,name);
            try(PackResources external=local!=null?local.open():null){
                var art=builtin(name);
                for(var change:items.entrySet()){
                    if(!name.equals(change.getValue())||(external==null&&art.isEmpty()))continue;
                    if(change.getKey()==Slot.MACE){
                        loadMace(overlay,external);
                        if(external!=null)continue;
                        builtinMace(overlay,art);
                    }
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
        if(blocks!=null)builtin(blocks).forEach((id,data)->{
            if(isBlockTexture(id))overlay.images.put(id,data);
        });
        if(!overlay.images.isEmpty())result.add(overlay);
        Pack external=blocks==null?null:local(repo,blocks);
        if(external!=null)result.add(new BlockLayer(external.open()));
        sections.forEach((slot,id)->result.add(new PackSections(local(repo,id).open(),slot)));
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
    static boolean isBlockTexture(Identifier id){
        String path=id.getPath();
        return id.getNamespace().equals("minecraft")&&path.startsWith("textures/block/")&&
            (path.endsWith(".png")||path.endsWith(".png.mcmeta"));
    }

    // Keep the ZIP open for Minecraft to stream textures and animation metadata on demand.
    private static final class BlockLayer extends AbstractPackResources {
        private final PackResources pack;
        BlockLayer(PackResources pack){
            super(new PackLocationInfo("visionmod:blocks",Component.literal("Vision · Блоки"),PackSource.BUILT_IN,Optional.empty()));
            this.pack=pack;
        }
        public Set<String> getNamespaces(PackType type){return type==CLIENT_RESOURCES?Set.of("minecraft"):Set.of();}
        public IoSupplier<InputStream> getRootResource(String... elements){return null;}
        public IoSupplier<InputStream> getResource(PackType type,Identifier id){
            return type==CLIENT_RESOURCES&&isBlockTexture(id)?pack.getResource(type,id):null;
        }
        public void listResources(PackType type,String namespace,String path,PackResources.ResourceOutput output){
            if(type!=CLIENT_RESOURCES||!"minecraft".equals(namespace))return;
            if(!path.isEmpty()&&!path.equals("textures")&&!path.equals("textures/block")&&!path.startsWith("textures/block/"))return;
            pack.listResources(type,namespace,path.startsWith("textures/block")?path:"textures/block",(id,data)->{
                if(isBlockTexture(id))output.accept(id,data);
            });
        }
        public void close(){pack.close();}
    }
    private static final class TextureLayer extends AbstractPackResources {
        final Map<Identifier,byte[]> images=new HashMap<>();
        TextureLayer(){
            super(new PackLocationInfo("visionmod:mix",Component.literal("Vision · Ресурспаки"),PackSource.BUILT_IN,Optional.empty()));
        }
        public Set<String> getNamespaces(PackType type){return type==CLIENT_RESOURCES?
            images.keySet().stream().map(Identifier::getNamespace).collect(java.util.stream.Collectors.toUnmodifiableSet()):Set.of();}
        public IoSupplier<InputStream> getRootResource(String... elements){return null;}
        public IoSupplier<InputStream> getResource(PackType type,Identifier id){
            byte[] data=type==CLIENT_RESOURCES?images.get(id):null;
            return data==null?null:()->new ByteArrayInputStream(data);
        }
        public void listResources(PackType type,String namespace,String path,PackResources.ResourceOutput output){
            if(type!=CLIENT_RESOURCES)return;
            String prefix=path.isEmpty()?"":path+"/";
            images.forEach((id,data)->{
                if(namespace.equals(id.getNamespace())&&id.getPath().startsWith(prefix))output.accept(id,()->new ByteArrayInputStream(data));
            });
        }
        public void close(){}
    }
}
