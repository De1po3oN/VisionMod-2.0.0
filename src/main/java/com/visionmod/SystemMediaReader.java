package com.visionmod;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** OS adapters run on one worker thread. close() terminates their child process. */
public final class SystemMediaReader implements AutoCloseable {
    private volatile Process process;
    private volatile boolean closed;
    public void read(Consumer<SystemMediaTrack> sink)throws Exception{
        read((track,observedNanos)->sink.accept(track));
    }
    public void read(BiConsumer<SystemMediaTrack,Long> sink)throws Exception{
        if(closed)return;
        String os=System.getProperty("os.name","").toLowerCase(Locale.ROOT);
        if(os.contains("win"))readWindows(sink);
        else if(os.contains("linux"))readLinux(sink);
        else throw new UnsupportedOperationException("System media needs Windows or Linux");
    }
    @Override public void close(){closed=true;Process p=process;if(p!=null)p.destroyForcibly();}
    private void readWindows(BiConsumer<SystemMediaTrack,Long> sink)throws Exception{
        String script;
        try(var in=SystemMediaReader.class.getResourceAsStream("/visionmod/media-session.ps1")){
            if(in==null)throw new java.io.IOException("Missing system media reader");
            script=new String(in.readAllBytes(),StandardCharsets.UTF_8);
        }
        String encoded=Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
        // Fixed, bundled script; track metadata is never interpolated into commands.
        String systemRoot=System.getenv("SystemRoot");
        String powershell=(systemRoot==null?"C:\\Windows":systemRoot)+"\\System32\\WindowsPowerShell\\v1.0\\powershell.exe";
        if(closed)return;
        process=new ProcessBuilder(powershell,"-NoLogo","-NoProfile","-NonInteractive","-EncodedCommand",encoded)
            .redirectErrorStream(true).start();
        if(closed){close();return;}
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(process.getInputStream(),StandardCharsets.UTF_8))){
            String line;
            while(!closed&&(line=reader.readLine())!=null){
                long observedNanos=System.nanoTime();
                line=line.strip();
                if(line.isEmpty()||line.length()>16384)continue;
                if(!line.startsWith("{"))continue;
                SystemMediaTrack track;
                long transit;
                try{
                    var doc=JsonParser.parseString(line).getAsJsonObject();
                    transit=doc.has("observedMs")?Math.clamp(System.currentTimeMillis()-doc.get("observedMs").getAsLong(),0L,2000L):0;
                    track=decodeWindows(doc);
                }catch(RuntimeException ignored){continue;}
                sink.accept(track,observedNanos-transit*1_000_000L);
            }
        }
    }
    private SystemMediaTrack lastWindows;
    private long lastStamp;
    private boolean movingPosition;

    SystemMediaTrack decodeWindows(String line)throws IOException{
        return decodeWindows(JsonParser.parseString(line).getAsJsonObject());
    }
    private SystemMediaTrack decodeWindows(JsonObject doc)throws IOException{
        if(doc.has("error"))throw new IOException("Windows media API returned an error");
        if(!doc.has("title")){lastWindows=null;return null;}
        String artist=text(doc,"artist"),albumArtist=text(doc,"albumArtist");
        String subtitle=text(doc,"subtitle"),album=text(doc,"album");
        String url=SystemMediaTrack.publicTrackUrl(text(doc,"url"),subtitle,album);
        boolean sc=url.isBlank() && (SystemMediaTrack.soundCloudLabel(album) || SystemMediaTrack.soundCloudLabel(subtitle)
            || SystemMediaTrack.soundCloudLabel(artist) || SystemMediaTrack.soundCloudLabel(albumArtist));
        var track = new SystemMediaTrack(text(doc,"provider"),text(doc,"title"),SystemMediaTrack.credit(artist,albumArtist),
            doc.get("positionMs").getAsLong(),doc.get("paused").getAsBoolean(),doc.get("durationMs").getAsLong(),
            doc.get("rate").getAsDouble(),doc.get("positionKnown").getAsBoolean(),url,sc);
        // WinRT usually gives a fixed position and its observation time. Some players advance
        // Position themselves while keeping the timestamp. Adding age then counts playback twice.
        long stamp = doc.has("stampMs") ? doc.get("stampMs").getAsLong() : 0;
        if (lastWindows == null || stamp != lastStamp || !track.title().equals(lastWindows.title())
                || !track.artist().equals(lastWindows.artist()) || !track.provider().equals(lastWindows.provider())
                || !track.sourceUrl().equals(lastWindows.sourceUrl()) || track.isSoundCloud()!=lastWindows.isSoundCloud()) {
            movingPosition = false;
        } else if (track.positionMs() != lastWindows.positionMs()) movingPosition = true;
        lastWindows = track;
        lastStamp = stamp;
        // Some browsers advance Position but never populate LastUpdatedTime.
        // Confirm actual movement before trusting a timestamp-less sample.
        if (!track.positionKnown())return movingPosition && track.positionMs()>0 ? track.atPosition(track.positionMs()) : track;
        if (track.paused() || movingPosition || !doc.has("ageMs")) return track;
        long age = Math.clamp(doc.get("ageMs").getAsLong(), 0, 86_400_000L);
        long position = track.positionMs() + Math.round(age*track.playbackRate());
        return track.atPosition(track.durationMs() > 0 ? Math.min(position,track.durationMs()) : position);
    }
    private static String text(JsonObject doc,String key){
        if(!doc.has(key)||doc.get(key).isJsonNull())return "";
        return doc.get(key).getAsString();
    }
    private String command(String... args)throws IOException,InterruptedException{
        if(closed)return "";
        Process p=new ProcessBuilder(args).redirectError(ProcessBuilder.Redirect.DISCARD).start();process=p;
        if(closed){p.destroyForcibly();return "";}
        // Drain while the command runs so metadata does not get stuck in a full stdout pipe.
        var read=new FutureTask<>(()->p.getInputStream().readNBytes(32769));
        Thread.startVirtualThread(read);
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(2);
        try{
            byte[] output=read.get(2,TimeUnit.SECONDS);
            if(output.length>32768)throw new IOException("Media metadata too large");
            long remaining=Math.max(0,deadline-System.nanoTime());
            if(!p.waitFor(remaining,TimeUnit.NANOSECONDS))throw new IOException("Media command timed out");
            if(p.exitValue()!=0)throw new IOException("System media bus unavailable");
            return new String(output,StandardCharsets.UTF_8);
        }catch(TimeoutException e){throw new IOException("Media command timed out",e);}
        catch(ExecutionException e){throw new IOException("Cannot read media metadata",e.getCause());}
        finally{p.destroyForcibly();read.cancel(true);}
    }
    private void readLinux(BiConsumer<SystemMediaTrack,Long> sink)throws Exception{
        String preferred="";
        while(!closed){
            String names=command("gdbus","call","--session","--dest","org.freedesktop.DBus","--object-path",
                "/org/freedesktop/DBus","--method","org.freedesktop.DBus.ListNames");
            var matches=Pattern.compile("'(org\\.mpris\\.MediaPlayer2\\.[A-Za-z0-9_.-]+)'").matcher(names);
            var players=new LinkedHashSet<String>();
            while(matches.find())players.add(matches.group(1));
            if(players.remove(preferred))players.addFirst(preferred);
            SystemMediaTrack choice=null;
            long observedNanos=System.nanoTime(), deadline=observedNanos+TimeUnit.SECONDS.toNanos(2);
            int count=0;
            for(String source:players){
                if(closed||count++>=8||System.nanoTime()>=deadline)break;
                try{
                    long start=System.nanoTime();
                    String data=property(source,"GetAll");
                    long sampledAt=start+(System.nanoTime()-start)/2;
                    SystemMediaTrack track=SystemMediaTrack.fromMpris(source,data);
                    if(track.title().isBlank())continue;
                    if(!track.positionKnown()&&System.nanoTime()<deadline){
                        try{
                            start=System.nanoTime();
                            long millis=SystemMediaTrack.positionFromMprisProperty(property(source,"Get","Position"));
                            if(millis>=0){sampledAt=start+(System.nanoTime()-start)/2;track=track.atPosition(millis);}
                        }catch(IOException ignored){/* Position may be unsupported by this session. */}
                    }
                    if(choice==null||track.selectionScore()>choice.selectionScore()){
                        choice=track;
                        observedNanos=sampledAt;
                    }
                    if(track.selectionScore()==7)break;
                }catch(IOException ignored){ /* A player may close during enumeration. */ }
            }
            if(choice!=null)preferred=choice.provider();
            if(closed)return;
            sink.accept(choice,observedNanos);
            if(!closed)Thread.sleep(choice == null ? 500 : 200);
        }
    }
    private String property(String player,String method,String... properties)throws IOException,InterruptedException{
        String[] args={"gdbus","call","--session","--dest",player,"--object-path","/org/mpris/MediaPlayer2",
            "--method","org.freedesktop.DBus.Properties."+method,"org.mpris.MediaPlayer2.Player"};
        int length=args.length;
        args=java.util.Arrays.copyOf(args,length+properties.length);
        System.arraycopy(properties,0,args,length,properties.length);
        return command(args);
    }
}
