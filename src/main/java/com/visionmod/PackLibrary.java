package com.visionmod;

import com.google.gson.Gson;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipFile;

/** Fixed Modrinth versions. No network request until a download is requested. */
record PackLibrary(String name,String subject,String author,String project,int downloads,List<String> slots,String version,int size,String url,String sha512) {
    private static final List<PackLibrary> CATALOG=load();

    static List<PackLibrary> catalog(){return CATALOG;}
    private static List<PackLibrary> load(){
        try(var in=PackLibrary.class.getResourceAsStream("/visionmod/packs/catalog.json")){
            if(in!=null)return List.of(new Gson().fromJson(new InputStreamReader(in,StandardCharsets.UTF_8),PackLibrary[].class));
        }catch(IOException|RuntimeException ex){System.err.println("[Vision] Invalid resource pack catalog: "+ex);}
        return List.of();
    }
    String filename(){return "Vision-"+project+"-"+version+".zip";}
    String id(){return "file/"+filename();}
    String displaySize(){return displaySize(size);}
    static String displaySize(long bytes){
        return bytes<1048576?(bytes+1023)/1024+" КБ":String.format(Locale.ROOT,"%.1f МБ",bytes/1048576.0).replace('.',',');
    }
    String popularity(){
        return downloads<1_000_000?downloads/1000+" тыс.":
            String.format(Locale.ROOT,"%.1f млн",downloads/1_000_000.0).replace('.',',');
    }
    void download(Path directory)throws Exception{
        URI uri=URI.create(url);
        if(!"https".equals(uri.getScheme())||!"cdn.modrinth.com".equals(uri.getHost())||
            !project.matches("[a-z0-9-]+")||!version.matches("[a-zA-Z0-9]+")||size<=0||size>40*1024*1024)
            throw new IOException("Invalid catalog entry");
        Files.createDirectories(directory);
        if(Files.exists(directory.resolve(filename())))throw new FileAlreadyExistsException(filename());
        var request=HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(60))
            .header("User-Agent","VisionMod/2.0.0 (github.com/De1po3oN/VisionMod-2.0.0)").GET().build();
        try(var client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()){
            var reply=client.send(request,HttpResponse.BodyHandlers.ofInputStream());
            try(var in=reply.body()){
                if(reply.statusCode()!=200)throw new IOException("HTTP "+reply.statusCode());
                install(in,directory);
            }
        }
    }
    void install(InputStream data,Path directory)throws Exception{
        Path partial=Files.createTempFile(directory,".vision-",".part");
        try{
            var hash=MessageDigest.getInstance("SHA-512");
            try(var out=new DigestOutputStream(Files.newOutputStream(partial),hash)){
                byte[] buffer=new byte[32768];
                int read,total=0;
                while((read=data.read(buffer))!=-1){
                    total+=read;
                    if(total>size)throw new IOException("Unexpected file size");
                    out.write(buffer,0,read);
                }
                if(total!=size||!HexFormat.of().formatHex(hash.digest()).equals(sha512))throw new IOException("Checksum mismatch");
            }
            try(ZipFile zip=new ZipFile(partial.toFile())){
                if(zip.getEntry("pack.mcmeta")==null)throw new IOException("Missing pack.mcmeta");
            }
            Files.move(partial,directory.resolve(filename()));
        }finally{Files.deleteIfExists(partial);}
    }
}
