package com.visionmod;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Matches a catalog entry without flattening cover, live, acoustic or remix versions. */
public final class LyricsSearch {
    private static final Pattern TITLE_SEPARATOR = Pattern.compile("\\s*(?:—|–|\\|)\\s*|\\s+-\\s+");
    private static final Pattern FEATURING = Pattern.compile("(?iu)(?:^|\\s+|\\s*[\\[(]\\s*)(?:feat\\.?|ft\\.?|featuring|при уч(?:астии|\\.)|совместно с)\\s+");
    private static final Pattern FEATURED_TITLE = Pattern.compile("(?iu)\\s*[\\[(]\\s*(?:feat\\.?|ft\\.?|featuring|при уч(?:астии|\\.)|совместно с)\\s+[^\\]\\r\\n)]+[\\])]");
    private static final Pattern ARTIST_SEPARATOR = Pattern.compile("(?iu)(?:\\s+(?:&|x|х|×|\\+)\\s+|\\s*[,;]\\s*)");

    private static final Pattern LABEL = Pattern.compile("(?iu)\\s*[\\[(]([^\\[\\]()]+)[\\])]$");
    private static final String[] CYRILLIC = {
        "a","b","v","g","d","e","zh","z","i","y","k","l","m","n","o","p",
        "r","s","t","u","f","kh","ts","ch","sh","shch","","y","","e","yu","ya"
    };

    private static final Pattern SOUNDCLOUD_PAGE = Pattern.compile(
        "(?iu)^(?:Stream\\s+)?(.+?)\\s+by\\s+(.+?)\\s*\\|\\s*(?:Listen online for free on )?SoundCloud$");

    private static final Pattern LETTER_WORD = Pattern.compile("[\\p{IsCyrillic}a-zA-Z]++");
    private static final String LOOKALIKES = "aAcCeEoOpPxXyYkKMTBH";
    private static final String RUSSIAN   = "аАсСеЕоОрРхХуУкКМТВН";
    private static final Pattern AUDIO_FILE = Pattern.compile("(?i)\\.(?:mp3|wav|flac|m4a|ogg|opus)$");
    private static final Pattern NUMBERED_TRACK = Pattern.compile("^\\d{1,3}[.)]\\s+");
    private static final Pattern MASTER = Pattern.compile("(?iu)\\s+[-–—|]\\s+(?:\\d{4} remaster(?:ed)?|remaster(?:ed)?(?: \\d{4})?)$");

    public record Query(String artist, String title, String unsplitTitle) {
        public Query(String artist, String title) { this(artist, title, ""); }
    }

    private LyricsSearch() {}

    public static Query query(String artist, String title) {
        artist = cleanArtist(artist == null ? "" : artist.strip());
        title = title == null ? "" : title.replace('\u00a0',' ').replace('\u202f',' ').strip();
        title = title.replaceFirst("^[▶▷⏸⏵]\\uFE0F?\\s*", "");
        boolean yandex = title.matches("(?iu).*яндекс[ .]?музык[ае]$|.*yandex\\s*music$");
        if (artist.matches("(?iu)яндекс[ .]?музыка|yandex\\s*music|soundcloud")) artist = "";
        if (yandex) {
            title = title.replaceFirst("(?iu)\\s+(?:[—–-]\\s*)?слушать (?:онлайн|бесплатно)(?: бесплатно)? на яндекс[ .]?музыке$", "");
        }
        var page = SOUNDCLOUD_PAGE.matcher(title);
        if (page.matches()) {
            title = page.group(1);
            if (artist.isBlank() || artist.equalsIgnoreCase("SoundCloud")) artist = cleanArtist(page.group(2));
        }
        title = cleanTitle(title);
        String[] parts = TITLE_SEPARATOR.split(title, 2);
        if (parts.length == 2 && !parts[0].isBlank() && !parts[1].isBlank()) {
            String credit = cleanArtist(parts[0]);
            if (artist.isBlank() && yandex) return new Query(cleanArtist(parts[1]), parts[0].strip(), title);
            if (artist.isBlank()) return new Query(credit, parts[1].strip(), title);
            if (normalize(credit).equals(normalize(artist))) title = parts[1].strip();
            else if (normalize(cleanArtist(parts[1])).equals(normalize(artist))) title = parts[0].strip();
        }
        return new Query(artist, title);
    }

    // Recover Latin lookalikes only inside predominantly Cyrillic words, never
    // transliterate standalone artists or an English version label by appearance.
    private static String repairWord(String word) {
        int cyrillic=0;
        for (int i=0;i<word.length();i++) {
            char c=word.charAt(i);
            if (Character.UnicodeScript.of(c)==Character.UnicodeScript.CYRILLIC) cyrillic++;
            else if (LOOKALIKES.indexOf(c)<0) return word;
        }
        if (cyrillic==word.length() || cyrillic<=word.length()/2) return word;
        var fixed=new StringBuilder(word);
        for (int i=0;i<word.length();i++) {
            int pos=LOOKALIKES.indexOf(word.charAt(i));
            if(pos>=0) fixed.setCharAt(i,RUSSIAN.charAt(pos));
        }
        return fixed.toString();
    }

    private static String cleanArtist(String text) {
        return clean(text).replaceAll("(?iu)\\s*[-—–]\\s*(?:topic|official)\\s*$", "")
            .replaceAll("(?i)VEVO$", "").strip();
    }

    static String cleanTitle(String title) {
        String clean = FEATURED_TITLE.matcher(clean(title.replace('_',' '))).replaceAll("");
        if (AUDIO_FILE.matcher(title).find() || TITLE_SEPARATOR.matcher(clean).find())
            clean = NUMBERED_TRACK.matcher(clean).replaceFirst("");
        clean = MASTER.matcher(clean).replaceFirst("");
        return clean.replaceFirst("(?iu)\\s+[\\[(](?:prod(?:uced)?\\.?\\s+(?:by\\s+)?|прод\\.?\\s+)[^\\])]+[\\])]$", "")
            .replaceFirst("(?iu)\\s+(?:feat\\.?|ft\\.?|featuring|при уч(?:астии|\\.))\\s+[^\\[\\]()]+$", "").strip();
    }

    private static String clean(String text) {
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFKC);
        return LETTER_WORD.matcher(normalized).replaceAll(m -> repairWord(m.group()))
            .replaceAll("[\\u200b\\u200c\\u200d\\ufeff]", "")
            .replaceAll("(?U)\\s+", " ").strip()
            .replaceAll("(?iu)\\s+(?:#(?:fyp|viral|рек|рекомендации)|[\\p{So}\\uFE0F])+\\s*$", "")
            .replaceFirst("(?i)\\.(?:mp3|wav|flac|m4a|ogg|opus)$", "")
            .replaceAll("(?iu)\\s*(?:[—–|·]| - )\\s*(?:яндекс[ .]?музыка|yandex\\s*music|youtube music|spotify|soundcloud)\\s*$", "")
            .replaceAll("(?iu)\\s*[\\[(](?:official(?: music)?(?: (?:video|audio|visuali[sz]er|lyric video))?(?: (?:hd|4k))?|lyrics?(?: video)?|audio|visuali[sz]er|full version|полная версия|текст(?: песни)?|официальн(?:ое|ый) (?:видео|клип)|\\d{4} remaster(?:ed)?|remaster(?:ed)?(?: \\d{4})?)[\\])]", "")
            .replaceAll("(?U)\\s+", " ").strip();
    }

    static String normalizedWords(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFKD).replaceAll("\\p{M}", "")
            .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").strip();
    }

    private static String normalize(String text) { return normalizedWords(text).replace(" ", ""); }

    // Only compare complete transliterations, never a substring or an edit distance.
    static String latin(String value) {
        var result = new StringBuilder();
        for (char ch : value.toLowerCase(Locale.ROOT).toCharArray()) {
            if (ch >= 'а' && ch <= 'я') result.append(CYRILLIC[ch-'а']);
            else result.append(ch == 'ё' ? 'e' : ch);
        }
        return result.toString();
    }

    static boolean equivalent(String a, String b) {
        if (normalize(a).equals(normalize(b))) return true;
        String left = normalize(latin(a));
        return left.length() >= 3 && left.equals(normalize(latin(b)));
    }

    private static String withoutDuplicateAlias(String title) {
        var m = LABEL.matcher(title);
        if (!m.find()) return title;
        String base = title.substring(0,m.start()).strip();
        return !base.isBlank() && equivalent(base,m.group(1)) ? base : title;
    }

    static String field(JsonObject object, String key) {
        return object.has(key) && object.get(key).isJsonPrimitive() ? object.get(key).getAsString() : "";
    }

    public static String select(String json, Query query, long durationMs) {
        return selectResult(json, query, durationMs, "LRCLIB").timed();
    }

    public static boolean matches(String title, String artist, Query query) {
        return matchPenalty(title, artist, query) >= 0;
    }

    /** Exact artist credits win a tie. Inexact matches still require a matching primary credit. */
    static int matchPenalty(String title, String artist, Query query) {
        String wantedTitle = withoutDuplicateAlias(cleanTitle(query.title()));
        String actualTitle = withoutDuplicateAlias(cleanTitle(title));
        if (normalize(wantedTitle).isBlank()) return -1;
        int penalty = normalize(actualTitle).equals(normalize(wantedTitle)) ? 0 : 1;
        if (penalty != 0 && !equivalent(actualTitle, wantedTitle)) return -1;
        String actual = cleanArtist(artist), wanted = cleanArtist(query.artist());
        if (normalize(wanted).isBlank() || normalize(actual).equals(normalize(wanted))) return penalty;
        if (equivalent(actual,wanted)) return penalty + 1;
        List<String> actualCredits = artistCredits(artist);
        List<String> wantedCredits = artistCredits(query.artist());
        if (actualCredits.isEmpty() || wantedCredits.isEmpty()) return -1;
        boolean actualContainsWanted = actualCredits.containsAll(wantedCredits);
        boolean wantedContainsActual = wantedCredits.containsAll(actualCredits);
        if (actualContainsWanted && wantedContainsActual) return penalty;
        if (!actualCredits.getFirst().equals(wantedCredits.getFirst())) return -1;
        // Do not match two different collaborations by the primary artist alone.
        return actualContainsWanted || wantedContainsActual ? penalty + 1 : -1;
    }

    static String primaryArtistName(String artist) {
        String[] featured = FEATURING.split(cleanArtist(artist), 2);
        return ARTIST_SEPARATOR.split(featured[0], 2)[0].strip();
    }

    private static List<String> artistCredits(String artist) {
        String cleaned = FEATURING.matcher(cleanArtist(artist)).replaceAll(", ");
        return ARTIST_SEPARATOR.splitAsStream(cleaned).map(LyricsSearch::normalize).filter(credit -> !credit.isBlank()).toList();
    }

    /** A known duration is required to agree within five seconds. */
    static double durationDifference(JsonObject song, String key, double duration) {
        if (duration <= 0) return 0;
        try {
            double value = song.get(key).getAsDouble();
            return Double.isFinite(value) && value > 0 ? Math.abs(value - duration) : Double.POSITIVE_INFINITY;
        } catch (RuntimeException ignored) {
            return Double.POSITIVE_INFINITY;
        }
    }

    static long lengthMs(JsonObject song, String key, int multiplier) {
        try {
            double ms = song.get(key).getAsDouble() * multiplier;
            return ms > 0 && ms <= 86_400_000 ? Math.round(ms) : 0;
        } catch (RuntimeException ignored) { return 0; }
    }

    private record Candidate(JsonObject song, String artist, double difference, int penalty) {}

    public static LyricsResult selectResult(String json, Query query, long durationMs, String provider) {
        return selectResult(JsonParser.parseString(json), query, durationMs, provider);
    }

    private static List<Candidate> matchingRows(JsonElement root, Query query, long durationMs) {
        List<Candidate> candidates = new ArrayList<>();
        if (root.isJsonObject()) addCandidate(candidates, root, query, durationMs);
        else if (root.isJsonArray()) {
            var entries = root.getAsJsonArray();
            for (int i = 0; i < Math.min(entries.size(), 80); i++) addCandidate(candidates, entries.get(i), query, durationMs);
        }
        return candidates;
    }

    private static List<Candidate> candidates(JsonElement root, Query query, long durationMs) {
        var candidates = matchingRows(root,query,durationMs);
        double closest = candidates.stream().mapToDouble(Candidate::difference).min().orElse(0);
        if (query.artist().isBlank() && candidates.stream().filter(candidate -> candidate.difference() <= closest + 1.5)
            .map(LyricsSearch::artistKey).filter(artist -> !artist.isBlank()).distinct().limit(2).count() > 1) return List.of();
        if (query.artist().isBlank()) candidates.removeIf(c -> c.difference() > closest + 1.5);
        return candidates;
    }

    /** Only an inferred "A — B" may be read either way. Some catalogs contain both
     * orders for a song. Use matching duration first, then the better supported order. */
    private static Query preferredOrder(JsonElement root, Query query, long length) {
        if (query.unsplitTitle().isBlank() || query.artist().isBlank()) return query;
        var reversed = new Query(query.title(),query.artist());
        var direct = candidates(root,query,length);
        var other = candidates(root,reversed,length);
        if (length>0 && direct.isEmpty() && other.isEmpty()) {
            direct = candidates(root,query,0);
            other = candidates(root,reversed,0);
        }
        if (other.isEmpty()) return query;
        if (direct.isEmpty()) return reversed;
        double d1 = direct.stream().mapToDouble(Candidate::difference).min().orElseThrow();
        double d2 = other.stream().mapToDouble(Candidate::difference).min().orElseThrow();
        if (Math.abs(d1-d2)>1.5) return d2<d1 ? reversed : query;
        return other.size()>direct.size()*2 ? reversed : query;
    }

    // Catalogs with a separate lyrics endpoint must choose IDs before fetching any words.
    static List<JsonObject> recordings(JsonElement root, Query query, long length, boolean repost) {
        var matches = candidates(root,preferredOrder(root,query,length),length);
        if (matches.isEmpty()) {
            Query credit = embeddedCredit(root,query.title());
            if (credit != null) matches = candidates(root,credit,length);
        }
        if (matches.isEmpty() && repost && length > 0 && !query.artist().isBlank()) {
            matches = candidates(root,new Query("",query.title()),length).stream()
                .filter(c -> c.difference() <= 1.5).toList();
        }
        return matches.stream().sorted(java.util.Comparator.comparingDouble(c -> c.difference() + .5*c.penalty()))
            .map(Candidate::song).limit(2).toList();
    }

    private static LyricsResult selectResult(JsonElement root, Query query, long durationMs, String provider) {
        var candidates = candidates(root,query,durationMs);
        LyricsResult best = LyricsResult.EMPTY;
        double bestScore = Double.POSITIVE_INFINITY;
        for (Candidate candidate : candidates) {
            var words = new LyricsResult(field(candidate.song(), "syncedLyrics"), field(candidate.song(), "plainLyrics"), provider, lengthMs(candidate.song(),"duration",1000));
            if (!words.hasText()) continue;
            double score = candidate.difference() + candidate.penalty() * 0.5 + (words.timed().isBlank() ? 100 : 0);
            if (score < bestScore) { best = words; bestScore = score; }
        }
        return best;
    }

    /** Match every word on both sides of a missing separator. Reject ambiguous splits. */
    private static Query embeddedCredit(JsonElement root, String title) {
        if (!root.isJsonArray()) return null;
        String wanted = normalizedWords(title);
        if (!wanted.contains(" ")) return null;
        String identity = null;
        Query choice = null;
        var list = root.getAsJsonArray();
        for (int i = 0; i < Math.min(list.size(), 80); i++) {
            if (!list.get(i).isJsonObject()) continue;
            JsonObject entry = list.get(i).getAsJsonObject();
            String artist = field(entry,"artistName"), track = field(entry,"trackName");
            String a = normalizedWords(cleanArtist(artist)), t = normalizedWords(cleanTitle(track));
            if (a.isBlank() || t.isBlank() || !(wanted.equals(a+" "+t) || wanted.equals(t+" "+a))) continue;
            String key = a+"\n"+t;
            if (identity != null && !identity.equals(key)) return null;
            identity = key;
            if (choice == null) choice = new Query(artist, track);
        }
        return choice;
    }

    /** Reuse the same response for a manual picker. No candidate is selected
     * automatically when the title and player duration fit several performers. */
    private static LyricsResult titleOptions(JsonElement root,String title,long length,boolean repost) {
        var rows = matchingRows(root,new Query("",title),length);
        if (rows.size()<2) return LyricsResult.EMPTY;
        double nearest = rows.stream().mapToDouble(Candidate::difference).min().orElseThrow();
        double limit = repost ? 1.5 : nearest+1.5;
        rows.removeIf(c -> c.artist().isBlank() || c.difference()>limit);
        rows.sort(java.util.Comparator.comparingDouble(c -> c.difference()+.5*c.penalty()));
        var options=artistOptions(rows);
        if (options.isEmpty()) return LyricsResult.EMPTY;
        return new LyricsResult("","","Выбери исполнителя в «Поиске»",length,options);
    }

    private static String artistKey(Candidate c) {
        String artist=withoutDuplicateAlias(cleanArtist(field(c.song(),"artistName")));
        String credit=normalize(latin(artist));
        return credit.length()<3 ? c.artist() : credit;
    }

    private static List<LyricsResult.Vocal> artistOptions(List<Candidate> rows) {
        var artists = new java.util.LinkedHashMap<String,LyricsResult.Vocal>();
        for (Candidate c : rows) {
            var row=c.song();
            String artist=withoutDuplicateAlias(cleanArtist(field(row,"artistName")));
            String credit=artistKey(c);
            var existing=artists.get(credit);
            if (existing!=null && !existing.song().timed().isBlank()) continue;
            var song=new LyricsResult(field(row,"syncedLyrics"),field(row,"plainLyrics"),"LRCLIB",lengthMs(row,"duration",1000));
            if (!song.hasText() || (existing!=null && song.timed().isBlank())) continue;
            String label=artist+" — "+cleanTitle(field(row,"trackName"));
            artists.put(credit,new LyricsResult.Vocal(label,song));
        }
        return artists.values().stream().sorted(java.util.Comparator.comparing(v->v.song().timed().isBlank())).limit(20).toList();
    }

    static LyricsResult selectRecording(String json, Query query, long length, boolean fullTitleSearch, boolean soundCloud) {
        return selectRecording(json,query,length,fullTitleSearch,soundCloud,false);
    }

    static LyricsResult selectRecording(String json,Query query,long length,boolean fullTitleSearch,
                                         boolean soundCloud,boolean preview) {
        JsonElement root = JsonParser.parseString(json);
        var result=recording(root,query,length,fullTitleSearch,soundCloud);
        if (!preview || !fullTitleSearch || result.hasText() || result.needsChoice()) return result;
        // A browser may expose only the uploader. Keep plausible matches for
        // the picker without applying any clock until the recording is verified.
        var rows=matchingRows(root,new Query("",query.title()),length);
        rows.removeIf(c -> c.artist().isBlank());
        rows.sort(java.util.Comparator.comparingDouble(Candidate::difference));
        var options=artistOptions(rows);
        return options.isEmpty() ? result : new LyricsResult("","","Выбери исполнителя в «Поиске»",length,options);
    }

    private static LyricsResult recording(JsonElement root,Query query,long length,boolean fullTitleSearch,boolean soundCloud) {
        LyricsResult exact = selectResult(root, query, length, "LRCLIB");
        if (exact.hasText() || !fullTitleSearch) return exact;
        Query inferred = embeddedCredit(root, query.title());
        if (inferred != null) return selectResult(root, inferred, length, "LRCLIB · " + LyricVersions.label(inferred));
        if (query.artist().isBlank()) return titleOptions(root,query.title(),length,false);
        if (length==0 && !soundCloud) return LyricsResult.EMPTY;
        // A repost may name the uploader. Require an unambiguous title and a very close duration.
        if (soundCloud) {
            var song = selectResult(root, new Query("",query.title()), length, "≈ LRCLIB · SoundCloud");
            if (length>0 && Math.abs(song.durationMs()-length)<=1500 && song.hasText()) return song;
            var options = titleOptions(root,query.title(),length,true);
            if (options.needsChoice()) return options;
            if (length==0) return LyricsResult.EMPTY;
        }
        // Slightly longer releases may share words but have a different intro. Offer the
        // original for manual cue alignment without treating its clock as this recording's.
        var original = selectResult(root, query, 0, "LRCLIB");
        if (!original.hasText() || original.durationMs() == 0
                || Math.abs(original.durationMs()-length) > Math.min(length/10,15000)) return LyricsResult.EMPTY;
        var vocal = new LyricsResult.Vocal(LyricVersions.label(query), original);
        return new LyricsResult("",original.plain(),"Вокал · " + vocal.label(), length, List.of(vocal));
    }

    static LyricsResult.Vocal findVocal(String json, Query query, long length, boolean allowUploader) {
        return findVocal(JsonParser.parseString(json),query,length,allowUploader);
    }

    private static LyricsResult.Vocal findVocal(JsonElement root, Query query, long length, boolean allowUploader) {
        Query chosen = preferredOrder(root,query,length);
        LyricsResult words = original(root, chosen, length);
        if (!words.hasText() && !query.unsplitTitle().isBlank()) {
            chosen = new Query(chosen.title(),chosen.artist());
            words = original(root,chosen,length);
        }
        if (!words.hasText()) {
            Query inferred = embeddedCredit(root,query.title());
            if (inferred != null) {
                chosen = inferred;
                words = original(root, chosen, length);
            }
        }
        if (!words.hasText() && allowUploader && !query.artist().isBlank() && length > 0) {
            chosen = new Query("", query.title());
            words = selectResult(root, chosen, length, "LRCLIB");
            if (Math.abs(words.durationMs()-length)>1500) return null;
        }
        return words.hasText() ? new LyricsResult.Vocal(LyricVersions.label(chosen), words) : null;
    }

    /** For a repost the artist can be the uploader. Preserve explicit and embedded
     * credits first. Evaluate title-only candidates against the edit, not the uploader. */
    static LyricsResult editedRecording(String json,Query part,LyricVersions version,long playingMs,boolean repost) {
        var root=JsonParser.parseString(json);
        boolean byTitle=(repost || part.artist().isBlank()) && version.kind()!=LyricVersions.Kind.MASHUP
            && version.kind()!=LyricVersions.Kind.ORIGINAL && !version.splitCredit();
        long originalMs=version.originalLength(playingMs);
        if (!byTitle || !part.artist().isBlank() || embeddedCredit(root,part.title())!=null) {
            var credited=findVocal(root,part,originalMs,!byTitle && repost);
            if (credited!=null) return version.combine(List.of(credited),playingMs);
            if (!byTitle) return LyricsResult.EMPTY;
        }

        var rows=matchingRows(root,new Query("",part.title()),0);
        rows.removeIf(c -> c.artist().isBlank());
        if (rows.isEmpty()) return LyricsResult.EMPTY;
        rows.sort(java.util.Comparator.comparingLong(c -> Math.abs(lengthMs(c.song(),"duration",1000)-originalMs)));
        var likely=rows.stream().filter(c -> fitsEdit(version,playingMs,lengthMs(c.song(),"duration",1000))).toList();
        var options=artistOptions(likely);
        // Even an artist with no lyrics in this catalog can make the identity ambiguous.
        if (options.size()==1 && likely.stream().map(LyricsSearch::artistKey).distinct().limit(2).count()==1) {
            var result=version.combine(options,playingMs);
            if (!result.timed().isBlank()) return result;
        }
        boolean manualOnly=options.isEmpty();
        if (manualOnly) options=artistOptions(rows);
        if (options.isEmpty()) return LyricsResult.EMPTY;
        // Each possible vocal keeps its own corrected tempo. The picker still shows
        // the original length so the user can distinguish covers and releases.
        var choices=new ArrayList<LyricsResult.Vocal>();
        for (var vocal:options) {
            choices.add(version.combine(List.of(vocal),manualOnly ? 0 : playingMs).vocals().getFirst());
        }
        return new LyricsResult("","","Выбери оригинал в «Поиске»",playingMs,choices);
    }

    private static boolean fitsEdit(LyricVersions version,long playingMs,long sourceMs) {
        if (playingMs<=0 || sourceMs<=0 || version.kind()==LyricVersions.Kind.EDIT) return false;
        if (version.speed()>0) return Math.abs(version.originalLength(playingMs)-sourceMs)<=1500;
        double ratio=(double)playingMs/sourceMs;
        // Without a stated factor, near-identical lengths are weak evidence of a tempo change.
        return switch (version.kind()) {
            case FASTER -> ratio>=.60 && ratio<=.98;
            case SLOWER -> ratio>=1.02 && ratio<=1.65;
            default -> Math.abs(playingMs-sourceMs)<=1500;
        };
    }

    private static LyricsResult original(JsonElement root, Query query, long length) {
        LyricsResult close = selectResult(root, query, length, "LRCLIB");
        if (length==0 || !close.timed().isBlank()) return close;
        var release=selectResult(root,query,0,"LRCLIB");
        return !release.timed().isBlank() || !close.hasText() ? release : close;
    }

    private static void addCandidate(List<Candidate> candidates, JsonElement entry, Query query, long durationMs) {
        if (!entry.isJsonObject()) return;
        var song = entry.getAsJsonObject();
        String artist = field(song, "artistName");
        int penalty = matchPenalty(field(song, "trackName"), artist, query);
        if (penalty < 0) return;
        double difference = durationDifference(song, "duration", durationMs / 1000.0);
        if (difference > 5) return;
        candidates.add(new Candidate(song, normalize(cleanArtist(artist)), difference, penalty));
    }
}
