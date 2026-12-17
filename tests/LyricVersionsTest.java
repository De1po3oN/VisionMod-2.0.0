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
                case "q=Лесник Король и Шут", "q=Король и Шут Лесник", "q=Лесник" -> row("Король и Шут","Лесник",192);
                case "q=Король и Шут" -> row("Wrong","Король и Шут",154);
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
            var reverse=VisionLyricsLookup.fetchAll(base,base,base,null,
                LyricsSearch.query("Channel","Лесник — Король и Шут (sped up)"),154000,"","",true).get(5,TimeUnit.SECONDS);
            check(reverse.source().contains("Король и Шут — Лесник") && !reverse.timed().isBlank(),"Verified credits beat an unrelated upload of identical length");
            for (String sep:List.of(" × "," x "," х "," vs "," & "," / ")) {
                var duet=LyricVersions.parse(LyricsSearch.query("DJ","Король и Шут — Лесник"+sep+"Юг — Лето (мэшап)"));
                check(duet.parts().size()==2 && "Король и Шут".equals(duet.parts().getFirst().artist())
                    && "Юг".equals(duet.parts().getLast().artist()),"Band name in paired title "+sep);
                var credits=LyricVersions.parse(LyricsSearch.query("Король и Шут"+sep+"Юг","Лесник"+sep+"Лето (мешап)"));
                check(credits.parts().size()==2 && "Король и Шут".equals(credits.parts().getFirst().artist())
                    && "Юг".equals(credits.parts().getLast().artist()),"Band name in paired artists "+sep);
            }
            var two=lookup(base,"DJ","Король и Шут — Лесник × Юг — Лето (мешап)",156000);
            check(two.vocals().size()==2 && two.timed().isBlank(),"Retrieve both originals without using either as a clock");
            var reversedTitle=new LyricsSearch.Query("Небо","Певец","Небо — Певец");
            String ambiguous="["+row("Небо","Певец",100)+","+row("Певец","Небо",100)+","+row("Певец","Небо",101)+","+row("Певец","Небо",102)+"]";
            check(LyricsSearch.findVocal(ambiguous,reversedTitle,0,false).label().equals("Певец — Небо"),"Several verified releases outweigh a reversed duplicate");
            check(LyricsSearch.findVocal(ambiguous,new LyricsSearch.Query("Небо","Певец"),0,false).label().equals("Небо — Певец"),"Explicit artist has priority");
            for (String speed:List.of("(1.25x)","[1,25х]","(x1.25)","1.25×")) {
                var numeric=lookup(base,"Певец","Небо "+speed,80000);
                check(LrcTimeline.parse(numeric.timed()).cue(16000)==16000,"Numeric multiplier "+speed);
                check(numeric.vocals().getFirst().song().timed().equals(numeric.timed()),"Manual alignment uses corrected tempo "+speed);
            }
            var reduced=lookup(base,"Певец","Небо [0,8х]",125000);
            check(LrcTimeline.parse(reduced.timed()).cue(25000)==25000,"Decimal comma and Cyrillic x");
            var clip=lookup(base,"Певец","Небо (1.25x)",30000);
            check(clip.timed().isEmpty() && clip.vocals().size()==1,"Do not stretch a short clip into a whole song");
            var percent=lookup(base,"Певец","Небо (+25%)",80000);
            check(LrcTimeline.parse(percent.timed()).cue(16000)==16000,"Positive percent retimes original cues");
            var slower=lookup(base,"Певец","Небо (20% slower + reverb)",125000);
            check(LrcTimeline.parse(slower.timed()).cue(25000)==25000,"Negative percent retimes original cues");
            var shortClip=lookup(base,"Певец","Небо (ускорено на 25%)",70000);
            check(shortClip.timed().isEmpty() && shortClip.vocals().size()==1,"Mismatched percent clip requires alignment");
            check(LyricVersions.parse(LyricsSearch.query("Певец","Небо (2024)")).parts().isEmpty(),"Years are not speed multipliers");
            var partial=lookup(base,"DJ","Haze x Лето (mashup)",80000);
            check(partial.vocals().size()==1 && partial.vocals().getFirst().label().equals("Лето"),"ambiguous covers discarded, surviving part retained");
            check(LyricsSearch.query("Певец","Небо feat. Гость (prod. DJ).mp3").title().equals("Небо"),"production, featured artist and extension");
            check(LyricVersions.parse(LyricsSearch.query("Певец","Небо (Live)")).parts().isEmpty(),"no invented original for live version");
            check(LyricsSearch.findVocal("["+row("Band","Other",100)+"]",new LyricsSearch.Query("DJ","some other band"),100000,true)==null,"partial name not a credit");
        } finally { http.stop(0); }
    }

    private static void speedTags() {
        for (String tag:List.of("+25%","[25% faster]","(sped up by 25%)","(ускорено на 25%)","на 25% быстрее")) {
            var version=LyricVersions.parse(LyricsSearch.query("Uploader","Кино — Кукушка "+tag),true);
            check(version.kind()==LyricVersions.Kind.FASTER && version.originalLength(80000)==100000 &&
                version.parts().getFirst().equals(new LyricsSearch.Query("Кино","Кукушка")),"Speed-up repost "+tag);
        }
        for (String tag:List.of("-20%","[−20%]","(20% slower)","(slowed by 20%)","замедлено на 20%","[на 20% медленнее]")) {
            var version=LyricVersions.parse(LyricsSearch.query("Кино","Кукушка "+tag));
            check(version.kind()==LyricVersions.Kind.SLOWER && version.originalLength(125000)==100000 &&
                version.parts().getFirst().title().equals("Кукушка"),"Slowed recording "+tag);
        }
        var inferred=LyricVersions.parse(LyricsSearch.query("","Песня — 12,5% быстрее"));
        check(inferred.originalLength(80000)==90000 && inferred.parts().getFirst().equals(new LyricsSearch.Query("","Песня")),
            "Decimal percent after a browser title separator");
        for (String tag:List.of("(fast)","fast version","fast + reverb","fast & reverbed")) {
            var version=LyricVersions.parse(LyricsSearch.query("Band","Sky "+tag));
            check(version.kind()==LyricVersions.Kind.FASTER && version.parts().getFirst().title().equals("Sky"),"Fast edit "+tag);
        }
        for (String tag:List.of("(басс буст)","(реверберация)","(bass boosted +20%)")) {
            var version=LyricVersions.parse(LyricsSearch.query("Band","Sky "+tag));
            check(version.kind()==LyricVersions.Kind.TAGGED && version.speed()==0 && version.parts().getFirst().title().equals("Sky"),
                "Audio effect does not imply tempo "+tag);
        }
        for (String title:List.of("Live Fast","Fast Car","100% Pure Love","Song 20%","Song (100%)","Song (20% Off)"))
            check(LyricVersions.parse(LyricsSearch.query("Band",title)).parts().isEmpty(),"Literal name preserved "+title);
        for (String tag:List.of("(+25%) (0.8x)","(+25% slower)","[ускорено -10%]","(slowed by 60%)")) {
            var version=LyricVersions.parse(LyricsSearch.query("Band","Sky "+tag));
            check(version.speed()==0 && version.kind()==LyricVersions.Kind.EDIT,"Reject ambiguous or extreme speed "+tag);
        }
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
            for(long position:new long[]{3999,4000}) {
                VisionLyricsSource.receiveMediaTrack(new SystemMediaTrack("Chrome","New","DJ",position,true,0,rate,true),System.nanoTime());
                check(VisionLyricsSource.current().equals(position<4000?"One":"Two"),"line at "+position+" ms and "+rate+"x");
            }
        }
    }

    private static void paused(long time) {
        VisionLyricsSource.receiveMediaTrack(new SystemMediaTrack("Chrome","Mix","DJ",time,true,150000,1,true,"https://soundcloud.com/author/mix"),System.nanoTime());
    }

    private static void replay() throws Exception {
        VisionLyricsLookup.clearCache();
        var field=VisionLyricsLookup.class.getDeclaredField("CACHE");
        field.setAccessible(true);
        @SuppressWarnings("unchecked") var cache=(java.util.Map<String,LyricsResult>)field.get(null);
        String base="DJ\nMix\n150000\nsoundcloud:/artist/";
        var first = new LyricsResult("[00:00]Base","","Fixture",150000);
        var manual = new LyricsResult("[00:03]One\n[00:23]Two\n[00:43]Three","","Fixture",150000);
        cache.put(base+"session",first);
        cache.put(base+"other",first);
        cache.put(base+"session\noriginal:Band — Song",manual);
        java.util.function.BiConsumer<String,Integer> play=(source,pos)->{
            var track = new SystemMediaTrack("Chrome","Mix","DJ",pos,true,150000,1,true,"https://soundcloud.com/artist/"+source);
            VisionLyricsSource.receiveMediaTrack(track,System.nanoTime());
            VisionLyricsLookup.tick();
        };
        play.accept("session",30000);
        check(VisionLyricsLookup.searchOriginal("Band — Song"),"Choose an original from search");
        check(VisionLyricsSource.chooseVocal(0,0,true),"First cue accepted");
        play.accept("session",46000);
        check(VisionLyricsSource.refineTempo(0,1),"Second cue accepted");
        play.accept("other",62000);
        check(!VisionLyricsLookup.manualSearch() && !VisionLyricsSource.anchored(0) && VisionLyricsSource.current().equals("Base"),
            "A different SoundCloud upload cannot inherit an alignment with identical artist, title and duration");
        play.accept("session?in=playlist#t=62",62000);
        check(VisionLyricsLookup.manualSearch() && VisionLyricsSource.anchored(0) && VisionLyricsSource.current().equals("Three"),
            "Replay recalls manual original and tempo despite playlist and time parameters");
        play.accept("session",30000);
        check(VisionLyricsSource.current().equals("One"),"Recall survives a backward seek");
        VisionLyricsLookup.automaticSearch();
        play.accept("other",30000);
        play.accept("session",62000);
        check(!VisionLyricsLookup.manualSearch() && !VisionLyricsSource.anchored(0) && VisionLyricsSource.current().equals("Base"),
            "Auto removes the saved choice for the next play");
        check(VisionLyricsSource.chooseVocal(0,0,true),"Can set another anchor");
        VisionLyricsLookup.clearCache();
        cache.put(base+"session",first);
        play.accept("session",62000);
        check(!VisionLyricsSource.anchored(0),"Clearing the cache also removes remembered cues");
        VisionLyricsSource.clearMediaTrack();
    }

    public static void main(String[] args) throws Exception {
        speedTags();
        versions();
        sync();
        replay();
        System.out.println("PASS: "+checks+" modified lyric, mashup, native position and multi-point sync assertions");
    }
}
