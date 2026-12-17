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
        assert entries.size()==10;
        assert entries.stream().map(PackLibrary::id).distinct().count()==10;
        for(var p:entries){
            assert p.url().startsWith("https://cdn.modrinth.com/data/")&&p.url().contains("/versions/"+p.version()+"/");
            assert p.sha512().matches("[0-9a-f]{128}")&&p.size()>0&&p.downloads()>0;
            assert !p.slots().isEmpty();
        }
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
