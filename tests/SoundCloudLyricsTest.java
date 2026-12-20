package com.visionmod;

import com.google.gson.JsonObject;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** Synthetic oEmbed fixtures. No public calls or downloaded lyrics required. */
public final class SoundCloudLyricsTest {
    private static int checks;
    private static final String TEXT = "Первая строка\nВторой пример\nТестовая строчка\nПоследняя строка";
    private static void check(boolean ok,String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }

    private static String json(String description) {
        var result = new JsonObject();
        result.addProperty("provider_name","SoundCloud");
        result.addProperty("description",description);
        result.addProperty("html","<iframe src='https://local.invalid'></iframe>");
        return result.toString();
    }

    private static LyricsResult parse(String text) {
        return SoundCloudLyrics.parse(json(text),60_000);
    }

    public static void main(String[] args) throws Exception {
        for (String label: new String[]{"Текст песни:","[Куплет 1: Автор]","[Lyrics]","Verse 1:","(Припев)"}) {
            var song = parse("Описание\nhttps://example.com\n"+label+"\n"+TEXT+"\n\n@creator\nРеклама");
            check(song.plain().equals(TEXT) && song.timed().isEmpty() && song.durationMs()==60_000,"Plain section "+label);
        }
        check(parse("Lyrics:\n"+TEXT.replace("\nТестовая","\n[Chorus]\nТестовая")+"\nStream on Spotify").plain().equals(TEXT),
            "Repeated section labels and promotion");
        for (String invalid:new String[]{null,"",TEXT,"Lyrics by Musician\n"+TEXT,"Lyrics\nВесь текст на сайте\nhttps://example.com",
            "Куплет:\nслово\nслово\nслово\nслово\nслово\nслово","Текст:\nhttps://example.com\nwww.example.com\n@artist\n#music",
            "Lyrics:\n"+TEXT+"\n"+"x".repeat(24_000),"Tracklist:\n[00:02]Song one\n[00:03]Song two\n[00:04]Song three",
            "[00:02]A — One\n[00:10]B — Two\n[00:30]C — Three"}) {
            check(!parse(invalid).hasText(),"Description without reliable lyrics");
        }
        check(parse("Текст песни:\n"+TEXT+"\nПодписывайся на канал\nЕщё новости").plain().equals(TEXT),"Russian credits removed");
        check(!parse("[Куплет 2]\n@автор\n"+TEXT).hasText(),"No promotion after a heading");
        var lrc = parse("My song\n[offset:500]\n[00:01.00]Start here\n[00:10]Middle line\n[00:21]Final line\nFollow me");
        check(lrc.hasText() && LrcTimeline.parse(lrc.timed()).cue(10_600)==10_500 && !lrc.plain().contains("Follow"),"Real timestamps with offset");
        var tooLong = parse("Lyrics:\n[00:01]First\n[01:17]Second");
        check(tooLong.timed().isEmpty() && tooLong.plain().contains("Second"),"Clock outside duration");
        check(!SoundCloudLyrics.parse("{",3000).hasText(),"Malformed reply");
        check(!SoundCloudLyrics.parse(json("Lyrics:\n"+TEXT).replace("SoundCloud","Other"),3000).hasText(),"Invalid provider");

        var server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        URI base = URI.create("http://127.0.0.1:"+server.getAddress().getPort());
        var count = new AtomicInteger();
        var bad = new AtomicInteger();
        var status = new AtomicInteger(200);
        var body = new AtomicReference<>(json("Текст песни:\n"+TEXT));
        server.createContext("/oembed",exchange -> {
            count.incrementAndGet();
            String query = URLDecoder.decode(exchange.getRequestURI().getRawQuery(),StandardCharsets.UTF_8);
            if (!query.equals("format=json&url=https://soundcloud.com/user/song") ||
                exchange.getRequestHeaders().containsKey("Authorization")) bad.incrementAndGet();
            byte[] data = body.get().getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status.get(),data.length);
            try (var out = exchange.getResponseBody()) { out.write(data); }
        });
        server.start();
        try {
            var flight = new LyricsHttp.Flight();
            for (String url:new String[]{"","file:///tmp/a.mp3","https://soundcloud.com.evil.example/user/song",
                "https://soundcloud.com/user/song/s-private","https://soundcloud.com/user/song?secret_token=private",
                "https://soundcloud.com/search/sounds","https://other@soundcloud.com/user/song",
                "https://soundcloud.com/user/%2Fs-private","https://soundcloud.com/user/sets","https://soundcloud.com:123/user/song"}) {
                check(!SoundCloudLyrics.fetch(base,url,0,flight).get(2,TimeUnit.SECONDS).hasText(),"Only public links");
            }
            check(count.get()==0,"No requests for unrelated or private links");
            String url = "https://m.soundcloud.com/user/song/?si=tracking#t=11";
            check(SoundCloudLyrics.fetch(base,url,0,flight).get(2,TimeUnit.SECONDS).plain().equals(TEXT),"Public oEmbed request");
            status.set(429);
            check(!SoundCloudLyrics.fetch(base,url,0,flight).get(2,TimeUnit.SECONDS).hasText(),"Provider unavailable");
            status.set(200);
            body.set(json("Lyrics\n"+TEXT+"x".repeat(100_000)));
            check(!SoundCloudLyrics.fetch(base,url,0,flight).get(2,TimeUnit.SECONDS).hasText(),"Large response");
            flight.cancel();
            check(!SoundCloudLyrics.fetch(base,url,0,flight).get(2,TimeUnit.SECONDS).hasText(),"Cancelled request");
            check(count.get()==3 && bad.get()==0,"Bounded public requests without secrets or context");
        } finally { server.stop(0); }
        System.out.println("PASS: "+checks+" public SoundCloud oEmbed, lyric extraction and URL isolation assertions");
    }
}
