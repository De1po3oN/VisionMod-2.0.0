package com.visionmod;

import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.nio.file.*;
import java.security.MessageDigest;

public final class PackLibraryTest {
    private static PackLibrary fixture(byte[] bytes)throws Exception{
        var digest=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-512").digest(bytes));
        return new PackLibrary("Test","test","test","test",0,List.of("MACE"),"123",bytes.length,"",digest);
    }
    private static void reject(PackLibrary pack,byte[] bytes,Path folder)throws Exception{
        try{
            pack.install(new ByteArrayInputStream(bytes),folder);
            throw new AssertionError("Invalid archive or overwrite accepted");
        }catch(IOException expected){
            try(var files=Files.list(folder)){
                if(files.anyMatch(f->f.toString().endsWith(".part")))throw new AssertionError("Leaked partial file");
            }
        }
    }
    private static void builtin(String name)throws IOException{
        var files=new HashMap<String,byte[]>();
        try(var input=PackLibraryTest.class.getResourceAsStream("/visionmod/packs/"+name+".zip");
            var zip=new ZipInputStream(Objects.requireNonNull(input,name))){
            for(ZipEntry e;(e=zip.getNextEntry())!=null;){
                var data=zip.readAllBytes();
                assert files.put(e.getName(),data)==null : "Duplicate resource "+e.getName();
            }
        }
        var root="assets/minecraft/";
        var textures=root+"textures/";
        for(String path:List.of("gui/container/inventory","gui/container/creative_inventory/tab_inventory",
            "gui/container/generic_54","gui/sprites/hud/hotbar","gui/sprites/hud/hotbar_selection","item/vision_mace","item/mace"))
            assert files.containsKey(textures+path+".png") : name+" "+path;
        for(String material:List.of("diamond","netherite","gold","iron","chainmail","copper")){
            for(String layer:List.of("humanoid","humanoid_leggings"))
                assert files.containsKey(textures+"entity/equipment/"+layer+"/"+material+".png") : name+" "+material;
            for(String piece:List.of("helmet","chestplate","leggings","boots")){
                String icon=(material.equals("gold")?"golden":material)+"_"+piece;
                assert files.containsKey(textures+"item/"+icon+".png") : name+" "+icon;
            }
        }
        var item=com.google.gson.JsonParser.parseString(new String(files.get(root+"items/mace.json"),
            java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("model");
        var hands=item.getAsJsonArray("cases").get(0).getAsJsonObject();
        assert hands.getAsJsonArray("when").size()==4;
        assert hands.getAsJsonObject("model").get("model").getAsString().equals("minecraft:item/vision_mace");
        assert item.getAsJsonObject("fallback").get("model").getAsString().equals("minecraft:item/mace");
        var model=com.google.gson.JsonParser.parseString(new String(files.get(root+"models/item/vision_mace.json"),
            java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        assert !model.getAsJsonArray("elements").isEmpty()&&model.getAsJsonObject("textures").has("particle");
    }
    public static void main(String[] args)throws Exception{
        var entries=PackLibrary.catalog();
        assert entries.size()==10;
        assert entries.stream().map(PackLibrary::id).distinct().count()==10;
        for(var p:entries){
            assert p.url().startsWith("https://cdn.modrinth.com/data/")&&p.url().contains("/versions/"+p.version()+"/");
            assert p.sha512().matches("[0-9a-f]{128}")&&p.size()>0&&p.downloads()>0;
            assert !p.slots().isEmpty();
        }
        for(String slot:List.of("INVENTORY","ARMOR"))
            assert entries.stream().filter(p->p.slots().contains(slot)).count()==5;
        for(String style:List.of("Aurora","Sakura","Ember","Abyss","Jade","Solar","Glacier","Amethyst","Eclipse","Mirage"))
            builtin(style);
        System.out.println("PASS: 10 builtin inventories, 60 armor sets, 3D mace models and item selectors");
        var dir=Path.of(args[0]);
        var out=new ByteArrayOutputStream();
        try(var zip=new ZipOutputStream(out)){
            zip.putNextEntry(new ZipEntry("pack.mcmeta"));
            zip.write("{}".getBytes());
        }
        var data=out.toByteArray();
        var pack=fixture(data);
        reject(pack,Arrays.copyOf(data,data.length-1),dir);
        reject(pack,Arrays.copyOf(data,data.length+1),dir);
        reject(pack,new byte[data.length],dir);
        reject(fixture(new byte[8]),new byte[8],dir);
        pack.install(new ByteArrayInputStream(data),dir);
        assert Arrays.equals(data,Files.readAllBytes(dir.resolve(pack.filename())));
        Files.writeString(dir.resolve(pack.filename()),"existing");
        reject(pack,data,dir);
        assert Files.readString(dir.resolve(pack.filename())).equals("existing");
        System.out.println("PASS: PvP catalog, hashes, sizes, safe install and existing file protection");
    }
}
