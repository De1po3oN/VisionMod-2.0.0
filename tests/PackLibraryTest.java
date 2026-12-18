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
    public static void main(String[] args)throws Exception{
        var entries=PackLibrary.catalog();
        assert entries.size()>=20;
        assert entries.stream().map(PackLibrary::id).distinct().count()==entries.size();
        assert entries.stream().map(PackLibrary::project).distinct().count()==entries.size();
        int prev=Integer.MAX_VALUE;
        var groups=Set.of("SWORD","AXE","PICK","MACE","PEARL","WIND","APPLE","CRYSTAL","TOTEM","BLOCKS","INVENTORY","ARMOR");
        for(var p:entries){
            assert p.url().startsWith("https://cdn.modrinth.com/data/")&&p.url().contains("/versions/"+p.version()+"/");
            assert p.sha512().matches("[0-9a-f]{128}")&&p.size()>0&&p.downloads()>0;
            assert p.downloads()<=prev : "Catalog order "+p.name();
            prev=p.downloads();
            assert !p.name().isBlank()&&!p.author().isBlank()&&!p.subject().isBlank();
            assert !p.slots().isEmpty()&&groups.containsAll(p.slots());
            assert p.project().matches("[a-z0-9-]+")&&p.version().matches("[a-zA-Z0-9]+");
        }
        for(String slot:groups){
            int minimum=Set.of("BLOCKS","ARMOR","INVENTORY","SWORD").contains(slot)?10:1;
            assert entries.stream().filter(p->p.slots().contains(slot)).count()>=minimum : slot;
        }
        assert entries.stream().anyMatch(p->p.project().equals("mace-but-3d-resourcepack")&&p.slots().contains("MACE"));
        assert PackLibrary.displaySize(1).equals("1 КБ")&&PackLibrary.displaySize(1048576).equals("1,0 МБ");
        try(var files=Files.list(Path.of("src/main/resources/visionmod/packs"))){
            assert files.noneMatch(f->f.toString().endsWith(".zip")) : "Unexpected embedded pack";
        }
        System.out.println("PASS: ranked Modrinth catalog, slot coverage, no embedded packs");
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
