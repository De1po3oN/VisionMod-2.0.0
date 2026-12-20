package com.visionmod;

import java.util.regex.Pattern;

/** Additional search seeds only. Keep the system title intact for display and cache identity. */
final class RepostTitle {
    private static final String SITE = "(?:https?://)?(?:www\\.)?(?:[a-z0-9-]+\\.)+(?:ru|su|pro|com|net|org|me|cc|uz|kz|ua|club|online|music|top|xyz|link|fm|mp3)(?:/[a-z0-9_./-]*)?";
    private static final String PROMO = "(?:" + SITE + "|(?:tg|тг|telegram)\\s*[:=]\\s*@?[\\w.]+)";
    private static final Pattern LEADING = Pattern.compile("(?iu)^\\s*[\\[(]?"+PROMO+"[\\])]?(?:\\s*[-–—|:]\\s*|\\s+)");
    private static final Pattern TRAILING = Pattern.compile("(?iu)\\s+(?:[-–—|]\\s*)?(?:[\\[(]?"+PROMO+"[\\])]?|#[\\p{L}\\p{N}_]+|[\\[(](?:unreleased|leak(?:ed)?|слив|релиз|новинка|премьера|snip(?:pet)?|сниппет|полный трек|\\d{3}\\s*k(?:bps)?)[\\])]|[\\p{So}\\uFE0F]+)\\s*$");
    private static final Pattern EMBEDDED = Pattern.compile(
        "(?iu)[(\\[]\\s*(?:remix|ремикс|edit|original|оригинал|вокал|sample|сэмпл)(?:\\s+(?:of|на))?\\s*[:=]?\\s+([^()\\[\\]]{1,100}?(?:\\s+-\\s+|[–—])[^()\\[\\]]{1,100})[)\\]]");
    private RepostTitle() {}

    static String clean(String title) {
        String result=LEADING.matcher(title).replaceFirst("");
        for (int i=0;i<8;i++) {
            var match=TRAILING.matcher(result);
            if (!match.find()) break;
            result=result.substring(0,match.start()).strip();
        }
        // Removing trailing tags can expose a filename, feat. credit or producer suffix.
        if (result.isBlank() || result.equals(title)) return title;
        return LyricsSearch.cleanTitle(result);
    }

    static LyricsSearch.Query original(String title) {
        var match=EMBEDDED.matcher(title);
        if (!match.find()) return null;
        var song=LyricsSearch.query("",match.group(1));
        if (match.find() || song.artist().isBlank() || song.title().isBlank()) return null;
        return new LyricsSearch.Query(song.artist(),song.title());
    }
}
