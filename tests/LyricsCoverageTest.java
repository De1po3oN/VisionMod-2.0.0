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
    private static String track(String artist,String title,int seconds,String field,String text) {
        return "{\"artistName\":\""+artist+"\",\"trackName\":\""+title+"\",\"duration\":"+seconds+",\""+field+"\":\""+text+"\"}";
    }
    private static void variants() {
        var name=LyricsSearch.query("Кинo","Гpуппа крoви");
        check(name.equals(new LyricsSearch.Query("Кино","Группа крови")),"Repair confusable letters inside Cyrillic words");
        check(LyricsSearch.query("FACE","Pop X Кино").title().equals("Pop X Кино"),"Latin artist and words preserved");
        check(LyricsSearch.query("DJ","ФанDJ").title().equals("ФанDJ"),"Non-homoglyphs kept");
        check(LyricsSearch.query("","01. Кино - Группа крови.mp3").artist().equals("Кино"),"Track index before artist");
        check(LyricsSearch.query("Кино","04) Группа_крови.flac").title().equals("Группа крови"),"Numbered file");
        check(LyricsSearch.query("","50 Cent - In Da Club").artist().equals("50 Cent"),"Numbers in artist names");
        check(LyricsSearch.query("","01. Prelude").title().equals("01. Prelude"),"Numbered literal title");
        check(LyricsSearch.query("Кино","Кукушка - 2018 Remaster").title().equals("Кукушка"),"Master suffix");
        check(!LyricsSearch.matches("Песня","Кино",LyricsSearch.query("Кино","Песня - Live")),"Keep a live version distinct");
        var credited=LyricVersions.parse(LyricsSearch.query("DJ","Кино-Кукушка (slowed + reverb)"),true);
        check(credited.kind()==LyricVersions.Kind.SLOWER && credited.splitCredit() &&
            credited.parts().equals(java.util.List.of(new LyricsSearch.Query("Кино","Кукушка"))),"Unspaced repost credit");
        var mash=LyricVersions.parse(LyricsSearch.query("DJ","Кино-Кукушка x Король и Шут-Лесник (mashup)"),true);
        check(mash.parts().size()==2 && mash.parts().getLast().artist().equals("Король и Шут")
            && mash.parts().getFirst().title().equals("Кукушка"),"Mixed compact mashup credits");
        check(LyricVersions.parse(LyricsSearch.query("Кино","День-ночь")).parts().isEmpty(),"Trust explicit artist on a hyphenated title");
        check(LyricVersions.parse(LyricsSearch.query("DJ","Би-2"),true).parts().isEmpty(),"A band with a number stays intact");
        var sped=LyricVersions.parse(LyricsSearch.query("DJ","Король и Шут - Лесник // sped up"),true);
        check(sped.parts().getFirst().title().equals("Лесник") && sped.kind()==LyricVersions.Kind.FASTER,"Slashed speed tag");
        var sc=LyricVersions.parse(LyricsSearch.query("","Stream FACE_VLONE_(tik_tok_version) by STEALCLOUD | SoundCloud"),true);
        check(sc.parts().getFirst().title().equals("FACE VLONE"),"File-like repost on SoundCloud");
    }

    private static void options(URI base,AtomicReference<String> catalog) throws Exception {
        String north=track("Север","Звезда",189,"plainLyrics","Plain");
        String south=track("Юг","Звезда",200,"syncedLyrics","[00:02]Other");
        String timed=track("Север","Звезда",190,"syncedLyrics","[00:01]North");
        String live=track("Гость","Звезда (Live)",190,"syncedLyrics","[00:01]Live");
        catalog.set("["+north+","+timed+","+south+","+live+"]");
        var options=lookup(base,"","Звезда",0,false);
        check(options.needsChoice() && !options.hasText() && options.vocals().size()==2,"No guessed cover or live version");
        check(options.vocals().getFirst().label().equals("Север — Звезда") &&
            options.vocals().getFirst().song().timed().contains("North"),"One release per artist, prefer actual cues");
        check(lookup(base,"","Звезда",190000,false).timed().contains("North"),"Known duration can disambiguate");
        check(lookup(base,"Юг","Звезда",0,false).timed().contains("Other"),"Known singer can disambiguate");
        check(!lookup(base,"Другая группа","Звезда",0,false).needsChoice(),"Respect explicit non-SoundCloud credits");
        catalog.set("["+north+","+timed+","+south.replace("200","190")+"]");
        var repost=lookup(base,"Uploader","Звезда",190000,true);
        check(repost.needsChoice() && repost.vocals().size()==2,"Ambiguous repost, narrow length window");
        check(!lookup(base,"Uploader","Звезда",193000,true).needsChoice(),"Do not weaken repost duration threshold");
        var sorted=options.rankChoices(200000);
        check(sorted.needsChoice() && sorted.vocals().getFirst().label().equals("Юг — Звезда"),"Nearest duration first without selecting it");
        check(options.rankChoices(0)==options && options.vocals().getFirst().label().equals("Север — Звезда"),"Unknown length retains original order");
        String aliases="["+track("Кино","Звезда",190,"syncedLyrics","[00:01]One")+","
            +track("Kino [Кино]","Звезда",190,"syncedLyrics","[00:01]Two")+","+south+"]";
        check(LyricsSearch.selectRecording(aliases,new LyricsSearch.Query("","Звезда"),0,true,false).vocals().size()==2,
            "Fold full artist transliterations and bilingual duplicate credits in the picker");
        String many=java.util.stream.IntStream.range(0,25).mapToObj(i->track("Artist "+i,"Title",180,"plainLyrics","Word"))
            .collect(java.util.stream.Collectors.joining(",","[","]"));
        check(LyricsSearch.selectRecording(many,new LyricsSearch.Query("","Title"),0,true,false).vocals().size()==20,"Bounded results");
        VisionLyricsSource.receiveMediaTrack("Test","DJ","Микс",5000,true);
        VisionLyricsSource.setMediaLyrics("DJ","Микс",options);
        check(VisionLyricsSource.current().isEmpty() && VisionLyricsSource.status().contains("Выбери"),"No preview in the world");
        check(VisionLyricsSource.chooseVocal(1,0,true) && VisionLyricsSource.current().equals("Other"),"Choose a different artist explicitly");
        VisionLyricsSource.clearMediaTrack();
        catalog.set("[]");
    }

    private static void repostEdits(URI base,AtomicReference<String> catalog) throws Exception {
        var tail=new LyricsResult("[00:10]Begin\n[02:46]End","","Fixture",155000);
        check(tail.timed().isEmpty() && tail.plain().equals("Begin\nEnd"),"Reject out-of-range clocks while keeping the words");
        check(!new LyricsResult("[00:10]Begin\n[02:46]","","Fixture",155000).timed().isEmpty(),"Ignore a trailing silence tag");
        check(!new LyricsResult("[02:37]Near","","Fixture",155000).timed().isEmpty(),"Allow a little duration rounding");
        check(new LyricsResult("[offset:+3000]\n[02:35]Late","","Fixture",155000).timed().isEmpty(),"Check the effective time with LRC offset");
        String early=track("Север","Свет",155,"syncedLyrics","[00:10]Wrong clock\\n[02:46]Late");
        String good=track("Север","Свет",190,"syncedLyrics","[00:10]First\\n[01:10]Second\\n[01:20]Third");
        String live=track("Кавер","Свет (Live)",190,"syncedLyrics","[00:05]Live");
        String alt=track("Запад","Свет",190,"syncedLyrics","[00:05]Cover");
        String duplicate=track("Sever","Свет",190,"plainLyrics","Text");
        catalog.set("["+early+","+live+","+good+","+duplicate+"]");
        var basic=lookup(base,"DJ","Свет",190000,true);
        check(basic.timed().contains("First"),"Fold duplicate credits when validating a precise repost");
        var sped=lookup(base,"DJ","Свет sped up",154000,true);
        check(sped.source().contains("Север — Свет") && sped.timed().contains("First"),"Select real artist behind uploader and drop impossible clock");
        check(LrcTimeline.parse(sped.timed()).cue(8105)==8105,"Use the full studio recording for the relative tempo");
        var credited=lookup(base,"Север","Свет (sped up)",154000,false);
        check(credited.timed().equals(sped.timed()),"The closer, defective reissue must not hide the usable source");
        var slower=lookup(base,"DJ","Свет (slowed + reverb)",228000,true);
        check(LrcTimeline.parse(slower.timed()).cue(12000)==12000,"Unambiguous slowed repost");
        var rate=lookup(base,"DJ","Свет (+25%)",152000,true);
        check(LrcTimeline.parse(rate.timed()).cue(8000)==8000 && rate.vocals().getFirst().recordingMs()==190000,"Stated tempo with original display length");
        check(!lookup(base,"DJ","Свет (+25%)",152000,false).hasText(),"An explicit non-repost artist is not interchangeable");
        check(!lookup(base,"DJ","Запад — Свет (+25%)",152000,true).hasText(),"A named singer overrides the repost heuristic");
        var unknown=lookup(base,"DJ","Свет (slowed)",0,true);
        check(unknown.needsChoice() && unknown.vocals().getFirst().song().timed().contains("First"),"Unknown duration still offers the available vocal");
        var cut=lookup(base,"DJ","Свет (+25%)",21000,true);
        check(cut.needsChoice() && cut.timed().isBlank() && cut.plain().isBlank(),"Never guess the intro of a cut");
        check(cut.vocals().getFirst().recordingMs()==190000 && cut.vocals().getFirst().song().durationMs()==152000,
            "Keep source and adjusted length separate");
        VisionLyricsSource.receiveMediaTrack("Test","DJ","Cut",3000,true);
        VisionLyricsSource.setMediaLyrics("DJ","Cut",cut);
        check(VisionLyricsSource.current().isEmpty() && VisionLyricsSource.chooseVocal(0,1,true),"Explicit line selection for a clip");
        VisionLyricsSource.receiveMediaTrack("Test","DJ","Cut",10999,true);
        check(VisionLyricsSource.current().equals("Second"),"Manual clip before next cue");
        VisionLyricsSource.receiveMediaTrack("Test","DJ","Cut",11000,true);
        check(VisionLyricsSource.current().equals("Third"),"Manual clip preserves the stated speed");
        VisionLyricsSource.clearMediaTrack();
        catalog.set("["+good+","+alt+","+live+"]");
        var tied=lookup(base,"DJ","Свет (+25%)",152000,true);
        check(tied.needsChoice() && tied.vocals().size()==2 && tied.vocals().getLast().label().equals("Запад — Свет"),
            "Two matching singers require user selection, no live version");
        check(LrcTimeline.parse(tied.vocals().getLast().song().timed()).cue(4000)==4000,"Each offered singer has their own adjusted clock");
        var edited=lookup(base,"DJ","Свет (TikTok edit)",22000,true);
        check(edited.needsChoice() && edited.vocals().size()==2 && edited.timed().isBlank(),"TikTok cuts keep the original lyrics available");
        catalog.set("[]");
    }

    public static void main(String[] args)throws Exception {
        variants();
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
            options(base,catalog);
            repostEdits(base,catalog);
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
