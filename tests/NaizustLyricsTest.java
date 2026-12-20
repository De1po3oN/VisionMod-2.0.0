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

/** Synthetic WordPress responses, never a request to an external catalogue. */
public final class NaizustLyricsTest {
    private static final String ARTIST = "Север & Юг", TITLE = "Фонарик";
    private static final String CREDIT = "Север &#038; Юг &#8212; Фонарик";
    private static final String BODY = """
        <h2>Слушать трек</h2><p><iframe src="https://invalid.invalid/">Реклама</iframe></p>
        <h2>Текст песни Север &amp; Юг — Фонарик</h2>
        <p>Куплет 1:<br />Первая&nbsp;строка<br>Вторая &amp; третья</p>
        <p>[Припев]<br/>Снова <strong>свет</strong> &#x2014; &#36;5&#8230;</p>
        <h2>О чём песня</h2><p>Описание</p><script>не исполняется</script>
        """;
    private static String row(String title, String content) {
        var item = new JsonObject();
        var name = new JsonObject();
        var text = new JsonObject();
        name.addProperty("rendered", title);
        text.addProperty("rendered", content);
        text.addProperty("protected", false);
        item.add("title", name);
        item.add("content", text);
        return item.toString();
    }
    private static LyricsResult fetch(URI service, String artist, String title) throws Exception {
        return NaizustLyrics.fetch(service, LyricsSearch.query(artist,title), new LyricsHttp.Flight())
            .get(5,TimeUnit.SECONDS);
    }

    public static void main(String[] args) throws Exception {
        var body = new AtomicReference<>("["+row(CREDIT,BODY)+"]");
        var query = new AtomicReference<String>();
        var status = new AtomicInteger(200);
        var calls = new AtomicInteger();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/wp-json/wp/v2/posts", exchange -> {
            calls.incrementAndGet();
            query.set(URLDecoder.decode(exchange.getRequestURI().getRawQuery(),StandardCharsets.UTF_8));
            var bytes = body.get().getBytes(StandardCharsets.UTF_8);
            boolean privateData = exchange.getRequestHeaders().containsKey("Authorization");
            exchange.sendResponseHeaders(privateData ? 401 : status.get(),bytes.length);
            try (var out = exchange.getResponseBody()) { out.write(bytes); }
        });
        server.start();
        try {
            var service = URI.create("http://127.0.0.1:"+server.getAddress().getPort());
            assert !fetch(null,ARTIST,TITLE).hasText();
            assert !fetch(service,"",TITLE).hasText();
            assert !fetch(service,ARTIST,"").hasText();
            assert !fetch(service,"Artist","Title").hasText();
            var flight = new LyricsHttp.Flight();
            flight.cancel();
            assert !NaizustLyrics.fetch(service,LyricsSearch.query(ARTIST,TITLE),flight).join().hasText();
            assert calls.get()==0;

            var result = fetch(service,ARTIST,TITLE);
            assert result.plain().equals("Первая строка\nВторая & третья\nСнова свет — $5…") : result.plain();
            assert result.source().equals("Наизусть") && result.timed().isBlank() && result.durationMs()==0;
            assert calls.get()==1 && query.get().startsWith("search=Север Фонарик&search_columns[]=post_title&");
            assert !fetch(service,"Гость",TITLE).hasText();
            assert !fetch(service,ARTIST,TITLE+" (Live)").hasText();
            assert !fetch(service,ARTIST,"Свет").hasText();
            body.set("["+row(CREDIT,"<h2>Текст</h2><p>Один<br>Два<div>Рейтинг</div></p>")+"]");
            assert fetch(service,ARTIST,TITLE).plain().equals("Один\nДва");
            body.set(body.get().replace("false","true"));
            assert !fetch(service,ARTIST,TITLE).hasText();
            for(String bad : new String[]{"[]","{}", "bad json", "[{}]", "x".repeat(220000),
                    "["+row(CREDIT,"<p>Нет заголовка</p><p>Слушать</p>")+"]",
                    "["+row(CREDIT,"<h2>Текст</h2><script>line1\nline2</script>")+"]"}) {
                body.set(bad);
                assert !fetch(service,ARTIST,TITLE).hasText();
            }
            body.set("["+row(CREDIT,BODY)+"]");
            status.set(429);
            assert !fetch(service,ARTIST,TITLE).hasText();
            System.out.println("PASS: Naizust exact credits, text-only cleanup, privacy, cancellation and errors");
        } finally {
            server.stop(0);
        }
    }
}
