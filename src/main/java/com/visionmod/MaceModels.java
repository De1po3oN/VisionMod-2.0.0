package com.visionmod;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static net.minecraft.server.packs.PackType.CLIENT_RESOURCES;

/** Import just the mace's item definition, reachable models and textures. */
final class MaceModels {
    private static final Identifier ITEM = Identifier.withDefaultNamespace("items/mace.json");
    private static final Identifier BODY = Identifier.withDefaultNamespace("item/mace");
    private static final Identifier HAND = Identifier.withDefaultNamespace("item/mace_in_hand");
    private static final Identifier HANDLE = Identifier.withDefaultNamespace("item/handheld_mace");
    private static final Set<String> MACE_ASSETS = Set.of("item/mace", "item/handheld_mace",
        "item/mace_in_hand", "item/mace_spike", "item/mace_fusion_2d");

    private static Identifier model(Identifier id) { return id.withPrefix("models/").withSuffix(".json"); }
    private static Identifier texture(Identifier id) { return id.withPrefix("textures/").withSuffix(".png"); }
    private static boolean has(PackResources pack, Identifier id) {
        return pack != null && pack.getResource(CLIENT_RESOURCES,id) != null;
    }

    static boolean hasModel(PackResources pack) {
        return has(pack,ITEM) || has(pack,model(BODY)) || has(pack,model(HAND)) || has(pack,model(HANDLE));
    }

    static boolean available(PackResources pack) {
        return has(pack,texture(BODY)) || hasModel(pack);
    }

    static byte[] preview(PackResources pack) throws IOException {
        if (pack==null) return null;
        byte[] icon=VisionPacks.readFile(pack.getResource(CLIENT_RESOURCES,texture(BODY)),4<<20);
        // A held model's own UV sheet is not a GUI sprite.
        if (icon==null && hasModel(pack)) icon=VisionPacks.readFile(pack.getRootResource("pack.png"),2<<20);
        return icon;
    }

    private final PackResources pack;
    private final PackResources vanilla=Minecraft.getInstance().getVanillaPackResources();
    private final Map<Identifier,byte[]> assets=new HashMap<>();
    private final Set<Identifier> visiting=new HashSet<>();
    private int remainingBytes=16<<20;
    private int references;
    private MaceModels(PackResources pack) { this.pack=pack; }

    static void load(Map<Identifier,byte[]> images, PackResources external) throws IOException {
        if (external!=null && !available(external)) return;
        var importer=new MaceModels(external);
        importer.collect();
        // Commit only after the graph has been read successfully.
        for (var id:importer.assets.keySet()) {
            if (id.getPath().endsWith(".png")) images.remove(id.withSuffix(".mcmeta"));
        }
        images.putAll(importer.assets);
    }

    private void collect() throws IOException {
        // Always replace these defaults to prevent a 3D base leaking through a
        // flat override, or an unrelated base icon appearing in inventory.
        importTexture(BODY);
        importModel(HANDLE);
        importModel(BODY);
        JsonObject item;
        if (!has(pack,ITEM) && has(pack,model(HAND))) {
            // Some older packs ship the held geometry but no client item selector.
            item=JsonParser.parseString("""
                {"model":{"type":"minecraft:select","property":"minecraft:display_context",
                  "cases":[{"when":["gui","ground","fixed","on_shelf"],
                    "model":{"type":"minecraft:model","model":"minecraft:item/mace"}}],
                  "fallback":{"type":"minecraft:model","model":"minecraft:item/mace_in_hand"}}}
                """).getAsJsonObject();
        } else item=json(read(ITEM,true,1<<20));
        visit(item,0);
        putJson(ITEM,item);
    }

    private byte[] read(Identifier file,boolean fallback,int limit) throws IOException {
        var in=pack==null?null:pack.getResource(CLIENT_RESOURCES,file);
        if (in==null && fallback) in=vanilla.getResource(CLIENT_RESOURCES,file);
        if (in==null) {
            if (fallback) throw new IOException("Missing default mace resource "+file);
            return null;
        }
        byte[] bytes=VisionPacks.readFile(in,Math.min(limit,remainingBytes));
        if (bytes==null) throw new IOException("Mace pack resource too large: "+file);
        remainingBytes-=bytes.length;
        return bytes;
    }

    private static JsonObject json(byte[] bytes) throws IOException {
        try {
            return JsonParser.parseString(new String(bytes,StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (RuntimeException ex) {
            throw new IOException("Invalid mace model data",ex);
        }
    }

    private void putJson(Identifier file,JsonObject value) {
        assets.put(file,value.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static Identifier reference(String text) throws IOException {
        Identifier id=text.length()<=256?Identifier.tryParse(text):null;
        if (id==null || id.getNamespace().equals(".") || id.getNamespace().equals("..")
                || id.getPath().isEmpty() || id.getPath().startsWith("/") || id.getPath().contains("//")
                || id.getPath().contains("..") || ("/"+id.getPath()+"/").contains("/./"))
            throw new IOException("Unsafe resource identifier in mace model");
        return id;
    }

    // Do not replace e.g. a sword or a shared parent used by other items. The
    // vanilla item atlas automatically includes textures/item/ in every namespace.
    private static Identifier target(Identifier original,boolean sprite) {
        String path=original.getPath();
        if (MACE_ASSETS.contains(path) || (!original.getNamespace().equals("minecraft")
                && (!sprite || path.startsWith("item/")))) return original;
        return original.withPrefix("item/visionmod_mace/");
    }

    private Identifier importModel(Identifier id) throws IOException {
        if (++references>512 || visiting.size()>=32 || !visiting.add(id))
            throw new IOException("Too many or cyclic mace model references");
        try {
            var out=target(id,false);
            if (assets.containsKey(model(out))) return out;
            byte[] data=read(model(id),id.equals(BODY)||id.equals(HANDLE),1<<20);
            if (data==null) return id; // A standard parent supplied by Minecraft.
            JsonObject definition=json(data);
            visit(definition,0);
            // The catalog model has a 0.75 scale with no offset. Its head is cut
            // off at 16:10. Leave local custom packs and GUI transforms alone.
            if(pack!=null&&id.equals(HAND)&&PackLibrary.catalog().stream().anyMatch(entry->
                    entry.project().equals("mace-but-3d-resourcepack")&&entry.id().equals(pack.packId()))
                    &&definition.get("display") instanceof JsonObject display){
                for(String hand:java.util.List.of("righthand","lefthand")){
                    display.add("firstperson_"+hand,JsonParser.parseString(
                        "{\"rotation\":[0,18,8],\"translation\":[1.35,2.2,-1.7],\"scale\":[0.53,0.53,0.53]}"));
                    display.add("thirdperson_"+hand,JsonParser.parseString(
                        "{\"rotation\":[56,0,0],\"translation\":[0,1.2,1.8],\"scale\":[0.75,0.75,0.75]}"));
                }
            }
            if (definition.has("elements") && definition.get("textures") instanceof JsonObject slots
                    && !slots.has("particle") && !slots.isEmpty()) {
                // In particular Mace but 3D has only a numbered texture slot.
                slots.addProperty("particle","#"+slots.keySet().iterator().next());
            }
            putJson(model(out),definition);
            return out;
        } finally {
            visiting.remove(id);
        }
    }

    private Identifier importTexture(Identifier id) throws IOException {
        if (++references>512) throw new IOException("Too many mace textures");
        var out=target(id,true);
        var file=texture(out);
        if (assets.containsKey(file)) return out;
        byte[] data=read(texture(id),id.equals(BODY),4<<20);
        if (data==null) return id;
        assets.put(file,data);
        var meta=read(texture(id).withSuffix(".mcmeta"),false,64<<10);
        if (meta!=null) assets.put(file.withSuffix(".mcmeta"),meta);
        return out;
    }

    // Select, condition, range_dispatch and composite nodes may nest arbitrarily.
    private void visit(JsonElement node,int depth) throws IOException {
        if (depth>48) throw new IOException("Mace definition nested too deeply");
        if (node.isJsonArray()) {
            for (var child:node.getAsJsonArray()) visit(child,depth+1);
        } else if (node instanceof JsonObject object) {
            for (var entry:object.entrySet()) {
                var value=entry.getValue();
                String key=entry.getKey();
                if (key.equals("textures") && value instanceof JsonObject slots) {
                    for (var slot:slots.entrySet()) {
                        var ref=slot.getValue();
                        if (!ref.isJsonPrimitive() || !ref.getAsJsonPrimitive().isString() || ref.getAsString().startsWith("#")) continue;
                        slots.addProperty(slot.getKey(),importTexture(reference(ref.getAsString())).toString());
                    }
                } else if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() &&
                        (key.equals("model") || key.equals("parent") || key.equals("base"))) {
                    object.addProperty(key,importModel(reference(value.getAsString())).toString());
                } else visit(value,depth+1);
            }
        }
    }
}
