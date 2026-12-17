package com.visionmod;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public final class LyricsCoverageTest {
    private static int checks;
    private static void check(boolean ok,String reason) {
        checks++;
        if (!ok) throw new AssertionError(reason);
    }
    private static String song(String artist,String title,String id,long length) {
        return "{\"artists\":[{\"name\":\""+artist+"\"}],\"name\":\""+title+"\",\"duration\":"+length+",\"id\":\""+id+"\"}";
    }
    private static void reply(HttpExchange e,int code,String value) throws IOException {
        byte[] bytes=value.getBytes(StandardCharsets.UTF_8);
        e.sendResponseHeaders(code,bytes.length);
        try(var out=e.getResponseBody()){out.write(bytes);}
    }
    private static LyricsResult lookup(URI base,String artist,String title,long duration,boolean sc)throws Exception {
        return VisionLyricsLookup.fetchAll(base,base,base,base,LyricsSearch.query(artist,title),
            duration,"","",sc).get(6,TimeUnit.SECONDS);
    }
    public static void main(String[] args)throws Exception {
        var q=LyricsSearch.query("Кино","Кукушка");
        check(LyricsSearch.matches("Кукушка (Kukushka)","Kino",q),"Bilingual catalog credit");
        check(LyricsSearch.matches("Kukushka","Кино",q),"Full transliteration");
        check(!LyricsSearch.matches("Kukushka (Live)","Кино",q),"No mixing live and studio");
        check(!LyricsSearch.matches("Кукушка","Гагарина",q),"Wrong performer");
        check(LyricsSearch.query("","Кино—Кукушка [Official Lyric Video]").equals(
            new LyricsSearch.Query("Кино","Кукушка","Кино—Кукушка")),"Compact punctuation and video labels");
        var slow=LyricVersions.parse(LyricsSearch.query("","Лето — Slowed + Reverb"));
        check(slow.kind()==LyricVersions.Kind.SLOWER && slow.parts().getFirst().equals(new LyricsSearch.Query("","Лето")),"Inferred suffix");
        var fast=LyricVersions.parse(LyricsSearch.query("","Nightcore - Artist — Song"));
        check(fast.kind()==LyricVersions.Kind.FASTER && fast.parts().getFirst().equals(new LyricsSearch.Query("Artist","Song")),"Nightcore prefix");
        check(LyricVersions.parse(LyricsSearch.query("DJ","Лето [ускорённая версия]")).kind()==LyricVersions.Kind.FASTER,"Cyrillic speed tag");
        check(!NetEaseLyrics.parse("{\"nolyric\":true,\"lrc\":{\"lyric\":\"[00:00]Music\"}}",100000).hasText(),"Instrumental");
        check(!NetEaseLyrics.parse("{\"lrc\":{\"lyric\":\"[00:00.00-1] 作曲 : Example\\n[00:00]纯音乐，请欣赏\"}}",1).hasText(),"Credit-only response");
        check(NetEaseLyrics.parse("{\"lrc\":{\"lyric\":\"One\\nTwo\"}}",100000).timed().isEmpty(),"No synthetic clock");
        var window=new SystemMediaTrack("Chrome","Stream Song by Channel | Listen online for free on SoundCloud","",0,true);
        VisionLyricsSource.receiveMediaTrack(window,System.nanoTime());
        check(VisionLyricsSource.soundCloudTrack(),"Windows page title without source URL");
        VisionLyricsSource.clearMediaTrack();
        check(!VisionLyricsSource.soundCloudTrack(),"Service reset");
        var host=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var base=URI.create("http://127.0.0.1:"+host.getAddress().getPort());
        var alt=new AtomicInteger();
        var downloads=new AtomicInteger();
        var bad=new AtomicInteger();
        var catalog=new AtomicReference<>("[]");
        var matches=new AtomicReference<>("");
        var code=new AtomicInteger(200);
        host.createContext("/api/",e->reply(e,200,catalog.get()));
        host.createContext("/api/search/get",e->{
            alt.incrementAndGet();
            if(e.getRequestHeaders().containsKey("Authorization"))bad.incrementAndGet();
            reply(e,code.get(),"{\"result\":{\"songs\":["+matches.get()+"]}}");
        });
        host.createContext("/api/song/lyric",e->{
            downloads.incrementAndGet();
            if(e.getRequestHeaders().containsKey("Authorization"))bad.incrementAndGet();
            String query=e.getRequestURI().getRawQuery();
            if (query.startsWith("id=12&"))reply(e,200,"{\"lrc\":{\"lyric\":\"[00:10.00]One\\n[00:20.00]Two\"}}");
            else if (query.startsWith("id=13&"))reply(e,200,"{\"lrc\":{\"lyric\":\"Word\\nLine\"}}");
            else {bad.incrementAndGet();reply(e,404,"");}
        });
        host.createContext("/v1/",e->reply(e,404,""));
        host.start();
        try {
            String first=song("Кино","Кукушка","12",400000);
            matches.set(song("Other","Кукушка","666",400000)+","+song("Кино","Кукушка (Live)","666",400000)+","+
                song("Кино","Кукушка","666",510000)+","+song("Кино","Кукушка","../123",400000)+","+first);
            var r=lookup(base,"Кино","Кукушка",400000,false);
            check(r.source().equals("NetEase") && r.timed().contains("Two") && downloads.get()==1,"Backup catalog exact recording");
            matches.set(first+","+song("Other","Кукушка","14",400400));
            check(!lookup(base,"","Кукушка",400000,false).hasText(),"Ambiguous song");
            check(!lookup(base,"Uploader","Кукушка",400000,true).hasText(),"Ambiguous repost");
            matches.set(first);
            check(lookup(base,"Uploader","Кукушка",401000,true).timed().contains("One"),"Precise repost");
            check(!lookup(base,"Uploader","Кукушка",403000,true).hasText(),"Imprecise repost");
            check(!lookup(base,"Uploader","Кукушка",400000,false).hasText(),"Retain non-SoundCloud artist");
            var sped=lookup(base,"Кино","Кукушка (спид ап)",320000,false);
            check(LrcTimeline.parse(sped.timed()).cue(16000)==16000,"Alternate catalog can supply an original for retiming");
            matches.set(song("Кино","Кукушка","13",400000));
            var plain=lookup(base,"Кино","Кукушка",400000,false);
            check(plain.plain().equals("Word\nLine") && plain.timed().isEmpty(),"Plain-only fallback");
            matches.set(song("Кино","Кукушка","13",400000)+","+first);
            check(lookup(base,"Кино","Кукушка",400000,false).timed().contains("Two"),"Second release timed");
            matches.set(first);
            catalog.set("[{\"artistName\":\"Кино\",\"trackName\":\"Кукушка\",\"duration\":400,\"plainLyrics\":\"Plain\"}]");
            check(lookup(base,"Кино","Кукушка",400000,false).timed().contains("One"),"Alternate timestamps preferred");
            code.set(429);
            check(lookup(base,"Кино","Кукушка",400000,false).plain().equals("Plain"),"Plain survives rate limit");
            int before=alt.get();
            catalog.set("[{\"artistName\":\"Кино\",\"trackName\":\"Кукушка\",\"duration\":400,\"syncedLyrics\":\"[00:00]A\"}]");
            check(lookup(base,"Кино","Кукушка",400000,false).source().equals("LRCLIB") && before==alt.get(),"No extra provider on exact hit");
            code.set(200);
            // Hold the first service open until the backup has delivered its own timed result.
            var slowServer=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
            var release=new java.util.concurrent.CountDownLatch(1);
            var started=new java.util.concurrent.CountDownLatch(1);
            slowServer.createContext("/api/",e->{
                started.countDown();
                try { release.await(7,TimeUnit.SECONDS); }
                catch(InterruptedException ex){Thread.currentThread().interrupt();}
                finally {e.close();}
            });
            slowServer.start();
            try {
                var blocked=URI.create("http://127.0.0.1:"+slowServer.getAddress().getPort());
                var pending=VisionLyricsLookup.fetchAll(blocked,base,base,base,q,400000,
                    "test-only-credential","",false);
                check(started.await(2,TimeUnit.SECONDS),"Primary service request started");
                var early=pending.get(5,TimeUnit.SECONDS);
                check(early.source().equals("NetEase") && !early.timed().isBlank() && alt.get()==before+1,
                    "Backup runs once before the primary exits");
            } finally {release.countDown();slowServer.stop(0);}
            check(bad.get()==0,"No credential leaks, bogus IDs or unverified downloads");
        } finally {host.stop(0);}
        System.out.println("PASS: "+checks+" public catalog fallback, repost and transliteration assertions");
    }
}
