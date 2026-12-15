package com.visionmod;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class LyricVersionsTest {
    private static int checks;
    private static void check(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }

    private static String row(String artist,String title, double duration) {
        return "{\"trackName\":\""+title+"\",\"artistName\":\""+artist+"\",\"duration\":"+duration
            +",\"syncedLyrics\":\"[00:10]First\\n[00:20]Second\\n[00:30]\\n[01:00]End\"}";
    }

    private static LyricsResult lookup(URI base,String artist,String title,long duration) throws Exception {
        return VisionLyricsLookup.fetchAll(base,base,base,LyricsSearch.query(artist,title),duration,"").get(5,TimeUnit.SECONDS);
    }

    private static void versions() throws Exception {
        var http = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        URI base = URI.create("http://127.0.0.1:"+http.getAddress().getPort());
        AtomicInteger catalog = new AtomicInteger();
        http.createContext("/api/", e -> {
            catalog.incrementAndGet();
            String params=URLDecoder.decode(e.getRequestURI().getRawQuery(),StandardCharsets.UTF_8);
            String result = switch (params) {
                case "q=vlone face","q=face vlone" -> row("FACE","Other",142)+","+row("FACE","Vlone",143);
                case "q=Небо" -> row("Певец","Небо",100);
                case "q=Зима" -> row("Север","Зима",125);
                case "q=Лето" -> row("Юг","Лето",111);
                case "q=Haze" -> row("Band A","Haze",180)+","+row("Band B","Haze",180);
                case "q=Небо (Remix)" -> row("Певец","Небо (Remix)",82);
                default -> "";
            };
            byte[] bytes=("["+result+"]").getBytes(StandardCharsets.UTF_8);
            e.sendResponseHeaders(200,bytes.length);
            try (var output = e.getResponseBody()) { output.write(bytes); }
        });
        http.start();
        try {
            var track = lookup(base,"","Stream vlone face (tik-tok version) by STEALCLOUD | Listen online for free on SoundCloud",142237);
            check(track.source().contains("FACE — Vlone") && track.timed().contains("First"),"uploader, reversed credit, TikTok suffix");
            check(catalog.get()<=3,"bounded original recovery");
            check(lookup(base,"STEALCLOUD","face vlone",142237).timed().contains("First"),"embedded artist without separator");
            check(lookup(base,"STEALCLOUD","vlone face (tik tok version)",0).timed().isEmpty(),"unknown edit length not autosynced");
            String repost="["+row("Певец","Небо",100)+"]";
            var uploader=LyricsSearch.query("DJ","Небо");
            check(!LyricsSearch.selectRecording(repost,uploader,100500,true,true).timed().isEmpty(),"SoundCloud repost needs title and precise duration");
            check(!LyricsSearch.selectRecording(repost,uploader,100500,true,false).hasText(),"other services cannot ignore explicit artist");
            check(!LyricsSearch.selectRecording(repost,uploader,103000,true,true).hasText(),"weak timing match does not identify an uploader");
            var longer=lookup(base,"Певец","Небо",109000);
            check(longer.timed().isEmpty() && longer.vocals().size()==1,"different intro has real words for manual alignment");
            check(!lookup(base,"Певец","Небо",145000).hasText(),"different duration without an edit marker remains rejected");
            var faster=lookup(base,"Певец","Небо [sped up]",80000);
            var fast=LrcTimeline.parse(faster.timed());
            check(fast.cue(16000)==16000 && fast.at(15999).equals("First") && fast.at(24000).isEmpty(),"sped up scales timestamps and silent gaps");
            var slow=lookup(base,"Певец","Небо (slowed + reverb)",125000);
            check(LrcTimeline.parse(slow.timed()).cue(75000)==75000,"slower version follows original cues");
            var edit=lookup(base,"Певец","Небо (DJ remix)",53000);
            check(edit.hasText() && edit.timed().isEmpty() && !edit.vocals().getFirst().song().timed().isEmpty(),"short edit only offers original words until aligned");
            var exact=lookup(base,"Певец","Небо (Remix)",82000);
            check(exact.vocals().isEmpty() && !exact.timed().isBlank(),"exact remix before original");
            var mix=lookup(base,"DJ","Север - Зима x Юг - Лето (mashup)",125000);
            check(mix.vocals().size()==2 && mix.timed().isBlank(),"two originals with independent clocks even when the mix duration matches");
            check(mix.vocals().get(1).label().equals("Юг — Лето"),"second credit preserved");
            var split=lookup(base,"Север х Юг","Зима х Лето (мэшап)",90000);
            check(split.vocals().size()==2 && split.vocals().getFirst().label().equals("Север — Зима"),"Russian artist and song pairs");
            var partial=lookup(base,"DJ","Haze x Лето (mashup)",80000);
            check(partial.vocals().size()==1 && partial.vocals().getFirst().label().equals("Лето"),"ambiguous covers discarded, surviving part retained");
            check(LyricsSearch.query("Певец","Небо feat. Гость (prod. DJ).mp3").title().equals("Небо"),"production, featured artist and extension");
            check(LyricVersions.parse(LyricsSearch.query("Певец","Небо (Live)")).parts().isEmpty(),"no invented original for live version");
            check(LyricsSearch.findVocal("["+row("Band","Other",100)+"]",new LyricsSearch.Query("DJ","some other band"),100000,true)==null,"partial name not a credit");
        } finally { http.stop(0); }
    }

    private static void sync() throws Exception {
        try (var reader=new SystemMediaReader()) {
            String sample="{\"provider\":\"Chrome\",\"title\":\"Test\",\"artist\":\"DJ\",\"paused\":false,\"positionMs\":5000,"
                +"\"rate\":1.5,\"durationMs\":90000,\"positionKnown\":true,\"stampMs\":1,\"ageMs\":2000}";
            check(reader.decodeWindows(sample).positionMs()==8000,"WinRT timestamp is extrapolated once");
            check(reader.decodeWindows(sample.replace("5000","5500")).positionMs()==5500,"moving Windows clock with old timestamp cannot double count");
            check(reader.decodeWindows(sample.replace("false","true")).positionMs()==5000,"paused Windows clock is exact");
            check(reader.decodeWindows(sample.replace("stampMs\":1","stampMs\":2")).positionMs()==8000,"new observation resets age detection");
        }
        var sc=new SystemMediaTrack("Chrome","Mix","DJ",10000,false,150000,1,true,"https://soundcloud.com/author/mix");
        long now=System.nanoTime();
        VisionLyricsSource.receiveMediaTrack(sc,now-2_000_000_000);
        VisionLyricsSource.receiveMediaTrack(sc,now-1_000_000_000);
        check(VisionLyricsSource.playbackPosition()==11250,"frozen browser position bounded between polls");
        VisionLyricsSource.receiveMediaTrack(sc,now);
        check(VisionLyricsSource.playbackPosition()==11250,"repeated samples do not rewind");
        paused(30000);
        VisionLyricsSource.setMediaLyrics("DJ","Mix","[00:03]One\n[00:23]Two\n[00:43]One\n[01:43]Three");
        check(VisionLyricsSource.chooseVocal(0,0,true) && VisionLyricsSource.current().equals("One"),"align beyond five seconds on an ordinary LRC");
        paused(31000);
        check(!VisionLyricsSource.refineTempo(0,1),"too close anchors rejected");
        paused(46000);
        check(VisionLyricsSource.refineTempo(0,1) && VisionLyricsSource.current().equals("Two"),"two anchors measure 1.25 tempo");
        paused(62000);
        check(VisionLyricsSource.caption().cue()==43000,"later repeated line uses correct timestamp");
        paused(110000);
        check(VisionLyricsSource.current().equals("Three"),"tempo remains aligned at a distant cue");
        paused(71000);
        check(VisionLyricsSource.refineTempo(0,2) && VisionLyricsSource.caption().cue()==43000,"third mark applies new tempo");
        paused(46000);
        check(VisionLyricsSource.caption().cue()==23000,"later tempo change preserves second anchor");
        paused(70999);
        check(VisionLyricsSource.caption().cue()==23000,"previous segment ends at the correct millisecond");
        paused(30000);
        check(VisionLyricsSource.caption().cue()==3000,"backward seek restores first anchor");
        paused(29999);
        check(VisionLyricsSource.current().isEmpty(),"silence before anchor");
        VisionLyricsSource.receiveMediaTrack("Chrome","DJ","New",0,true);
        check(!VisionLyricsSource.anchored(0) && VisionLyricsSource.vocals().isEmpty(),"switch clears anchors and vocal selection");
        VisionLyricsSource.setMediaLyrics("DJ","New","[00:00]One\n[00:04]Two");
        for(double rate:new double[]{.5,1,1.5,2}) {
            long edge=4000-Math.round(1800*rate);
            for(int step=-1;step<=0;step++) {
                VisionLyricsSource.receiveMediaTrack(new SystemMediaTrack("Chrome","New","DJ",edge+step,true,0,rate,true),System.nanoTime());
                check(VisionLyricsSource.caption().upcoming().equals(step==0?"Two":""),"real time hint at "+rate+"x");
            }
        }
    }

    private static void paused(long time) {
        VisionLyricsSource.receiveMediaTrack(new SystemMediaTrack("Chrome","Mix","DJ",time,true,150000,1,true,"https://soundcloud.com/author/mix"),System.nanoTime());
    }

    public static void main(String[] args) throws Exception {
        versions();
        sync();
        System.out.println("PASS: "+checks+" modified lyric, mashup, native position and multi-point sync assertions");
    }
}
