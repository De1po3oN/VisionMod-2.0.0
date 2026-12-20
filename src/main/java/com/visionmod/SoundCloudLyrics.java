package com.visionmod;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

/** Last resort for self-published songs. Read only the public track's oEmbed description. */
final class SoundCloudLyrics {
    private static final String SOURCE = "Описание SoundCloud";
    private static final Pattern SECTION = Pattern.compile(
        "(?iU)^[\\[(]?\\s*(?:lyrics?|song lyrics|текст(?: песни| трека)?|слова песни|"
        + "verse|chorus|pre[- ]?chorus|bridge|hook|куплет|припев|предприпев|бридж|хук)"
        + "\\s*\\d{0,2}\\s*(?::\\s*[^\\]\\)]{1,60}[\\]\\)]|[\\]\\)]?)\\s*[:：-]?$");
    private static final Pattern LINK = Pattern.compile(
        "(?iU)https?://|www\\.|@\\w|\\b[\\p{L}\\d-]+\\.(?:com|net|org|io|ru|me|cc|gg|ly|fm|co|to|be|gl|рф)\\b|<[a-z/]");
    private static final Pattern PROMO = Pattern.compile(
        "(?iU)^(?:[#©℗]|(?:prod(?:uced)?\\.?|credits?|mixed|mastered|music by|written by|lyrics by|"
        + "follow|stream|download|out now|free download|subscribe|listen (?:on|to)|available on|"
        + "instagram|spotify|telegram|youtube|tiktok|сведение|продюсер|скачать|слушать|подписывайся|ссылки)\\b)");
    private static final Pattern OFFSET = Pattern.compile("(?i)\\[offset:[+-]?\\d{1,8}\\]");
    private static final Pattern TIME = Pattern.compile("^\\[\\d{1,3}:[0-5]\\d(?:[.:]\\d{1,3})?\\]");
    private static final Pattern TRACKLIST = Pattern.compile("(?iU)^(?:track ?list|timestamps|трек[- ]?лист|таймкоды)\\b");

    private SoundCloudLyrics() {}

    record Page(LyricsSearch.Query track, LyricsResult words) {}
    private static final Page EMPTY = new Page(new LyricsSearch.Query("",""),LyricsResult.EMPTY);

    static CompletableFuture<LyricsResult> fetch(URI service, String sourceUrl, long duration, LyricsHttp.Flight flight) {
        return page(service,sourceUrl,duration,flight).thenApply(Page::words);
    }

    static CompletableFuture<Page> page(URI service,String sourceUrl,long duration,LyricsHttp.Flight flight) {
        String path = SystemMediaTrack.soundCloudPath(sourceUrl);
        if (service == null || path.isEmpty() || flight.cancelled()) return CompletableFuture.completedFuture(EMPTY);
        // Never transmit share parameters, private links, playlist context or account credentials.
        URI request = service.resolve("/oembed?format=json&url=" + LyricsHttp.encode("https://soundcloud.com" + path));
        return LyricsHttp.get(request, "", flight, 96 * 1024).handle((reply,error) ->
            error != null || flight.cancelled() || reply.code() != 200 ? EMPTY : read(reply.text(),duration));
    }

    static LyricsResult parse(String json,long duration) { return read(json,duration).words(); }

    private static Page read(String json,long duration) {
        try {
            if (!(JsonParser.parseString(json) instanceof JsonObject data)
                    || !"SoundCloud".equalsIgnoreCase(LyricsSearch.field(data,"provider_name"))) return EMPTY;
            String name=LyricsSearch.field(data,"title").strip(), author=LyricsSearch.field(data,"author_name").strip();
            String suffix=" by "+author;
            if (!author.isBlank() && name.endsWith(suffix)) name=name.substring(0,name.length()-suffix.length());
            var query=name.length()<=200 && author.length()<=140 ? LyricsSearch.query(author,name) : EMPTY.track();
            return new Page(query,extract(data,duration));
        } catch (RuntimeException invalid) { return EMPTY; }
    }

    private static LyricsResult extract(JsonObject data, long duration) {
        String description = LyricsSearch.field(data,"description");
        if (description.isBlank() || description.length() > 24_000) return LyricsResult.EMPTY;

        var times = new ArrayList<String>();
        var words = new ArrayList<String>();
        boolean marked = false;
        int letters = 0;
        for (String line : description.replace('\u00a0',' ').split("\\R")) {
            line = line.strip();
            if (line.isEmpty()) continue;
            if (line.length()>360) {
                if (marked || !times.isEmpty()) break;
                continue;
            }
            if (SECTION.matcher(line).matches()) { marked = true; continue; }
            if (TRACKLIST.matcher(line).find()) break;
            if (LINK.matcher(line).find() || PROMO.matcher(line).find()) {
                if (!words.isEmpty() || !times.isEmpty()) break;
                marked = false;
                continue;
            }
            if (TIME.matcher(line).find() || OFFSET.matcher(line).matches()) {
                times.add(line);
            } else if (marked && line.length()<=180 && !line.startsWith("[")) {
                int count = (int)line.codePoints().filter(Character::isLetter).count();
                if (count>0) {
                    letters+=count;
                    words.add(line);
                }
            }
        }
        // Reject DJ tracklists and chapter markers. A pasted plain verse never
        // gains an artificial clock, even when the playback length is known.
        if (!times.isEmpty()) {
            String timed = String.join("\n",times);
            var rows = LrcTimeline.parse(timed).vocalLines();
            if (rows.size() >= (marked ? 2 : 3) && (marked || rows.stream().noneMatch(r -> r.text().matches(".*\\s[-—–]\\s.*"))))
                return new LyricsResult(timed,"",SOURCE,duration);
        }
        if (words.size()<4 || letters<24 || words.stream().distinct().limit(2).count()<2)
            return LyricsResult.EMPTY;
        return new LyricsResult("",String.join("\n",words),SOURCE,duration);
    }
}
