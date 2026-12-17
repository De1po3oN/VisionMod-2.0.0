package com.visionmod;

import com.google.gson.*;
import java.net.URI;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;
import static java.util.concurrent.CompletableFuture.completedFuture;

/** Public catalog fallback. Only title/artist and numeric song IDs leave the client. */
final class NetEaseLyrics {
    private NetEaseLyrics() {}
    private static final Pattern CREDIT = Pattern.compile(
        "(?iu)^(?:作词|作曲|编曲|制作人|录音|混音|母带|词|曲|lyricist|composer|arranger)\\s*[:：].*");
    private static final Pattern TIME = Pattern.compile("^\\s*(?:\\[\\d+:\\d+(?:[.:]\\d+)?(?:-\\d+)?\\])+\\s*");

    static CompletableFuture<LyricsResult> fetch(URI service, LyricsSearch.Query query, long duration,
            boolean repost, boolean original, LyricsHttp.Flight flight) {
        if (service == null || flight.alternateBlocked() || flight.cancelled() || query.title().isBlank())
            return completedFuture(LyricsResult.EMPTY);
        String term = (repost ? query.title() : query.artist()+" "+query.title()).strip();
        URI search = service.resolve("/api/search/get?s="+LyricsHttp.encode(term)+"&type=1&offset=0&limit=15");
        return LyricsHttp.get(search, "", flight, 512*1024).thenCompose(reply -> {
            if (!available(reply,flight)) return completedFuture(LyricsResult.EMPTY);
            var songs = catalog(reply.text());
            var matches = LyricsSearch.recordings(songs,query,duration,repost);
            if (matches.isEmpty() && original && duration>0)
                matches = LyricsSearch.recordings(songs,query,0,false);
            return read(service,matches,0,flight,LyricsResult.EMPTY);
        });
    }

    private static boolean available(LyricsHttp.Reply reply, LyricsHttp.Flight flight) {
        flight.alternateStatus(reply.code());
        return reply.code()==200 && !flight.cancelled();
    }

    // Convert only metadata into the same units and fields used to validate LRCLIB results.
    private static JsonArray catalog(String json) {
        JsonObject root=JsonParser.parseString(json).getAsJsonObject();
        JsonArray rows=new JsonArray();
        if (!(root.get("result") instanceof JsonObject result) || !(result.get("songs") instanceof JsonArray songs)) return rows;
        for (int i=0;i<Math.min(30,songs.size());i++) {
            if (!(songs.get(i) instanceof JsonObject song) || !(song.get("artists") instanceof JsonArray artists)) continue;
            String id=LyricsSearch.field(song,"id");
            if (!id.matches("[1-9][0-9]{0,18}")) continue;
            List<String> names=new ArrayList<>();
            for (var value:artists) if (value instanceof JsonObject artist) {
                String name=LyricsSearch.field(artist,"name");
                if (!name.isBlank()) names.add(name);
            }
            String title=LyricsSearch.field(song,"name");
            long duration=LyricsSearch.lengthMs(song,"duration",1);
            if (names.isEmpty() || title.isBlank() || duration==0) continue;
            JsonObject row=new JsonObject();
            row.addProperty("id",id);
            row.addProperty("trackName",title);
            row.addProperty("artistName",String.join(", ",names));
            row.addProperty("duration",duration/1000.0);
            rows.add(row);
        }
        return rows;
    }

    private static CompletableFuture<LyricsResult> read(URI service,List<JsonObject> songs,int i,
            LyricsHttp.Flight flight,LyricsResult best) {
        if (i>=songs.size() || flight.cancelled() || flight.alternateBlocked() || flight.remainingNanos()<=0)
            return completedFuture(best);
        var row=songs.get(i);
        URI uri=service.resolve("/api/song/lyric?id="+LyricsSearch.field(row,"id")+"&lv=-1&kv=-1&tv=-1");
        return LyricsHttp.get(uri,"",flight).thenCompose(reply -> {
            var song=available(reply,flight) ? parse(reply.text(),LyricsSearch.lengthMs(row,"duration",1000)) : LyricsResult.EMPTY;
            if (!song.timed().isBlank()) return completedFuture(song);
            return read(service,songs,i+1,flight,best.hasText()?best:song);
        }).exceptionally(error->best);
    }

    static LyricsResult parse(String json, long duration) {
        var root=JsonParser.parseString(json).getAsJsonObject();
        if ("true".equals(LyricsSearch.field(root,"nolyric")) || "true".equals(LyricsSearch.field(root,"uncollected"))
                || !(root.get("lrc") instanceof JsonObject lrc)) return LyricsResult.EMPTY;
        String raw=LyricsSearch.field(lrc,"lyric");
        if (raw.isBlank() || raw.length()>200_000) return LyricsResult.EMPTY;
        StringBuilder text=new StringBuilder();
        for (String line:raw.split("\\R")) {
            String word=TIME.matcher(line).replaceFirst("").strip();
            if (CREDIT.matcher(word).matches() || word.startsWith("纯音乐") || word.startsWith("此歌曲为没有填词")) continue;
            text.append(line).append('\n');
        }
        var timed=new LyricsResult(text.toString(),"","NetEase",duration);
        if (timed.hasText()) return timed;
        String plain=text.toString().replaceAll("(?m)^\\s*\\[[^\\]\\r\\n]+\\]\\s*","").strip();
        return plain.isBlank()?LyricsResult.EMPTY:new LyricsResult("",plain,"NetEase",duration);
    }
}
