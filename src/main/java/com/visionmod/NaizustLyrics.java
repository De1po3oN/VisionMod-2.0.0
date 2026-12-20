package com.visionmod;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static java.util.concurrent.CompletableFuture.completedFuture;

/** Plain Russian lyrics from Naizust's public WordPress REST API. No page or embed URLs are followed. */
final class NaizustLyrics {
    private static final Pattern CYRILLIC = Pattern.compile("\\p{IsCyrillic}");
    private static final Pattern TERM = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern ENTITY = Pattern.compile(
        "&(#(?:[0-9]{1,7}|[xX][0-9a-fA-F]{1,6})|amp|nbsp|quot|apos|laquo|raquo|hellip|[mn]dash|lt|gt);");
    private static final Pattern CREDIT = Pattern.compile("\\s*[—–]\\s*|\\s+-\\s+");
    private static final Pattern HEADING = Pattern.compile("(?iuU)<h2\\b[^<>]*>\\s*текст\\b[^<>]*</h2>");
    private static final Pattern FOOTER = Pattern.compile(
        "(?i)<(?:h[1-6]|div|ul|ol|script|style|iframe|aside|noscript|footer|section|figure|a)\\b|<!--");
    private static final Pattern BREAK = Pattern.compile("(?i)<(?:br\\s*/?|/?p(?:\\s[^<>]*)?)>");
    private static final Pattern TAG = Pattern.compile("<[^<>]*>");
    private static final Pattern LABEL = Pattern.compile(
        "(?iu)^\\[.{1,90}\\]$|^(?:куплет|припев|бридж|интро|аутро|verse|chorus|bridge|intro|outro)\\s*\\d{0,2}\\s*[:：]?$");

    private NaizustLyrics() {}

    static CompletableFuture<LyricsResult> fetch(URI service, LyricsSearch.Query query, LyricsHttp.Flight flight) {
        if (service == null || flight.cancelled() || query.artist().isBlank() || query.title().isBlank()
                || query.artist().length() > 160 || query.title().length() > 240)
            return completedFuture(LyricsResult.EMPTY);
        String artist = TERM.matcher(LyricsSearch.primaryArtistName(query.artist())).replaceAll(" ").strip();
        String title = TERM.matcher(query.title()).replaceAll(" ").strip();
        String term = artist+" "+title;
        if (artist.isEmpty() || title.isEmpty() || !CYRILLIC.matcher(term).find())
            return completedFuture(LyricsResult.EMPTY);

        // Restrict search to post titles. A full-text query is slow and can find unrelated lyrics.
        URI uri = service.resolve("/wp-json/wp/v2/posts?search="+LyricsHttp.encode(term)
            +"&search_columns%5B%5D=post_title&per_page=5&_fields=id,title,content");
        return LyricsHttp.get(uri,"",flight)
            .thenApply(reply -> reply.code()==200 && !flight.cancelled() ? select(reply.text(),query) : LyricsResult.EMPTY)
            .exceptionally(error -> LyricsResult.EMPTY);
    }

    private static String rendered(JsonObject row, String key) {
        if (!(row.get(key) instanceof JsonObject value)) return "";
        if (value.has("protected") && !"false".equals(LyricsSearch.field(value,"protected"))) return "";
        return LyricsSearch.field(value,"rendered");
    }

    private static LyricsResult select(String json, LyricsSearch.Query query) {
        if (!(JsonParser.parseString(json) instanceof JsonArray rows)) return LyricsResult.EMPTY;
        int penalty = Integer.MAX_VALUE;
        LyricsResult best = LyricsResult.EMPTY;
        for (int i=0; i<Math.min(5,rows.size()); i++) {
            if (!(rows.get(i) instanceof JsonObject row)) continue;
            String name = rendered(row,"title");
            if (name.isBlank() || name.length()>600) continue;
            var parts = CREDIT.split(decode(TAG.matcher(name).replaceAll("")),2);
            if (parts.length!=2 || parts[0].isBlank() || parts[1].isBlank()) continue;
            int score = LyricsSearch.matchPenalty(parts[1],parts[0],query);
            if (score<0 || score>=penalty) continue;
            String words = lyrics(rendered(row,"content"));
            if (words.isEmpty()) continue;
            best = new LyricsResult("",words,"Наизусть");
            penalty = score;
            if (score==0) break;
        }
        return best;
    }

    // The catalogue has a listening section before the lyrics and often a song summary after them.
    // Accept only its known lyric section. Never render HTML or interpret it as an LRC clock.
    private static String lyrics(String html) {
        Matcher heading = HEADING.matcher(html);
        if (!heading.find()) return "";
        Matcher footer = FOOTER.matcher(html);
        int start = heading.end();
        String block = html.substring(start,footer.find(start) ? footer.start() : html.length());
        block = BREAK.matcher(block).replaceAll("\n");
        block = decode(TAG.matcher(block).replaceAll(""));
        var lines = block.lines().map(String::strip)
            .filter(line -> !line.isBlank() && !LABEL.matcher(line).matches())
            .filter(line -> line.codePoints().anyMatch(Character::isLetterOrDigit))
            .toList();
        return lines.size()<2 ? "" : String.join("\n",lines);
    }

    private static String decode(String html) {
        return ENTITY.matcher(html).replaceAll(match -> {
            String token = match.group(1);
            int cp = switch (token) {
                case "amp" -> '&'; case "nbsp" -> ' '; case "apos" -> '\''; case "quot" -> '"';
                case "lt" -> '<'; case "gt" -> '>'; case "laquo" -> '«'; case "raquo" -> '»';
                case "mdash" -> '—'; case "ndash" -> '–'; case "hellip" -> '…';
                default -> token.charAt(1)=='x' || token.charAt(1)=='X'
                    ? Integer.parseInt(token.substring(2),16) : Integer.parseInt(token.substring(1));
            };
            if (!Character.isValidCodePoint(cp) || cp>=0xd800 && cp<=0xdfff || Character.isISOControl(cp))
                return "";
            return Matcher.quoteReplacement(Character.toString(cp));
        }).replace('\u00a0',' ');
    }
}
