package com.visionmod;

import com.sun.net.httpserver.HttpServer;
import com.visionmod.LyricsSearch.Query;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

public final class LyricsDiscoveryTest {
    private static final String RELEASE = """
        {"artistName":"Группа","trackName":"Песня","trackTimeMillis":142642}
        """;
    private static final String LYRICS = """
        {"trackName":"Песня","artistName":"Группа","duration":143,"syncedLyrics":"[00:02]First\\n[00:05]Second"}
        """;
    private static final String URL = "https://soundcloud.com/test/some_track";
    private static final Query DJ = new Query("DJ","Песня"), ARTIST = new Query("Группа","Песня");
    private static final List<String> requests = new CopyOnWriteArrayList<>();
    private static int checks;
    private static void check(boolean ok,String message) {
        checks++;
        if (!ok) throw new AssertionError(message+" "+requests);
    }
    private static String store(String... releases) { return "{\"results\":["+String.join(",",releases)+"]}"; }
    private static LyricsResult run(URI service,Query query,String source,boolean browser) throws Exception {
        requests.clear();
        return VisionLyricsLookup.fetchAll(service,null,null,null,query,142642,"",source,!browser,browser,
            new LyricsDiscovery(service,service,service)).get(5,TimeUnit.SECONDS);
    }
    public static void main(String[] args) throws Exception {
        String both=store(RELEASE,RELEASE.replace("Группа","Другая").replace("142642","142670"));
        check(ARTIST.equals(LyricsDiscovery.identify(store(RELEASE),DJ,142642,true)),"unique artist from duration");
        check(LyricsDiscovery.identify(store(RELEASE),DJ,0,true)==null,"no blind duration substitution");
        check(LyricsDiscovery.identify(store(RELEASE),DJ,145000,true)==null,"different recording");
        check(LyricsDiscovery.identify(store(RELEASE),DJ,142642,false)==null,"explicit artist must match");
        check(LyricsDiscovery.identify(both,DJ,142642,true)==null,"near tie");
        check(ARTIST.equals(LyricsDiscovery.identify(both,ARTIST,142642,true)),"exact credit breaks tie");
        check(ARTIST.equals(LyricsDiscovery.identify(store(RELEASE),new Query("DJ","Песня Группа"),0,false)),"reversed credit");
        String split=store(RELEASE.replace("Группа","До").replace("Песня","Рога"));
        check(LyricsDiscovery.identify(split,new Query("DJ","Дорога"),0,false)==null,"never split a single word");
        check(VisionLyricsLookup.searchInput("soundcloud.com/test/some_track?si=ref").title().equals(URL),"bare link");
        check(VisionLyricsLookup.searchInput(URL+"?secret_token=private")==null,"reject private link");
        check(VisionLyricsLookup.searchInput("soundcloud.com/test/some_track/s-private")==null,"private slug");
        check(VisionLyricsLookup.searchInput("https://example.org/test/some_track")==null,"reject other host");
        check(VisionLyricsLookup.searchInput("on.soundcloud.com/redirect")==null,"reject short link");
        check("голодный волк".equals(RepostTitle.clean("bazlab.pro голодный волк")),"site prefix");
        var remix=LyricVersions.parse(new Query("DJ","ВОВК (remix голодный - волк)"),true);
        check(remix.parts().size()==1 && LyricVersions.label(remix.parts().getFirst()).equals("голодный — волк"),"original inside remix title");
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/",exchange -> {
            try (exchange) {
                String path=exchange.getRequestURI().getPath();
                String q=URLDecoder.decode(exchange.getRequestURI().getRawQuery(), StandardCharsets.UTF_8);
                requests.add(path+"?"+q);
                String body=switch (path) {
                    case "/search" -> q.contains("term=Песня") ? store(RELEASE) : store();
                    case "/api/search" -> q.contains("artist_name=Группа") ? "["+LYRICS+"]"
                        : q.equals("q=Море") ? "["+LYRICS.replace("Песня","Море")+","+LYRICS.replace("Песня","Море").replace("Группа","Гости")+"]" : "[]";
                    case "/oembed" -> """
                        {"provider_name":"SoundCloud","title":"Песня by Группа","author_name":"Группа"}
                        """;
                    default -> "[]";
                };
                byte[] bytes=body.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200,bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
        try {
            var service=URI.create("http://127.0.0.1:"+server.getAddress().getPort());
            check(run(service,ARTIST,URL,false).timed().contains("First") && requests.size()==1,"direct match needs no discovery");
            check(run(service,DJ,"",true).timed().contains("Second"),"browser with uploader");
            check(requests.stream().anyMatch(x->x.startsWith("/search?country=ru")),"Russian music store");
            var uncertain=run(service,new Query("DJ","Море"),"",false);
            check(!uncertain.hasText() && uncertain.vocals().size()==2,"ambiguous song must only offer previews");
            var pasted=run(service,new Query("",URL+"?si=private"),"",false);
            check(pasted.timed().contains("First") && pasted.vocals().getFirst().label().equals("Группа — Песня"),"use public page credit");
            check(requests.stream().filter(x->x.contains("soundcloud.com")).toList().equals(List.of("/oembed?format=json&url="+URL)),
                "only oEmbed sees canonical path and no tracking data");
            check(run(service,new Query("DJ","clip 12"),URL+"?si=private",false).timed().contains("First"),"recover from slug");
            check(requests.stream().noneMatch(r->r.contains("private")),"strip share parameters on auto search");
        } finally { server.stop(0); }
        System.out.println("Lyrics discovery checks passed: "+checks);
    }
}
