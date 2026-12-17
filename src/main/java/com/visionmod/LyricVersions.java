package com.visionmod;

import com.visionmod.LyricsResult.Vocal;
import com.visionmod.LyricsSearch.Query;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** The exact recording is always searched before any of these alternatives. */
record LyricVersions(Kind kind, List<Query> parts, double speed, boolean splitCredit) {
    LyricVersions(Kind kind, List<Query> parts) { this(kind,parts,0,false); }
    enum Kind { ORIGINAL, TAGGED, FASTER, SLOWER, EDIT, MASHUP }
    private static final String FAST = "sped[ -]*up|speed[ -]*up|speeded[ -]*up|nightcore|ускор[её]нн[а-яё]*|ускорено|спид[ -]*ап";
    private static final String SLOW = "slow(?:ed)?(?:[ -]*down)?|замедл[её]н[а-яё]*|слоу(?:д)?";
    private static final String MIX = "mash[ -]*up|м[еэ]ш[ -]*ап";
    private static final String EDIT = "remix|rmx|ремикс|edit|эдит|bootleg|rework|flip|radio edit|нарезка|transition";
    private static final String TAG = "tik[ -]*tok|тик[ -]*ток|тт[ -]*версия|bass[ -]*boost(?:ed)?|reverb|8d|tiktok[ -]*edit";
    private static final String ALL = FAST + "|" + SLOW + "|" + MIX + "|" + EDIT + "|" + TAG;
    // A numeric multiplier must be a separate version label. Never eat the x between two songs.
    private static final String RATE = "(?:[xх×]\\s*[012][.,]\\d{1,3}|[012][.,]\\d{1,3}\\s*[xх×])";
    private static final Pattern RATE_LABEL = Pattern.compile("(?iu)(?:^|\\s)("+RATE+")(?=\\s|$)");
    private static final Pattern BRACKET = Pattern.compile("[\\[(]([^\\[\\]()]+)[\\])]");
    private static final Pattern TRAILING = Pattern.compile("(?iu)(?:\\s+(?:[-–—|]|//+)\\s+|\\s+)(?:(?:super|ultra|very|сильно)\\s+)?(?:"
        + ALL + "|" + RATE + ")(?:(?:\\s*[+&]\\s*|\\s+(?:and|и)\\s+)(?:reverb|реверб|bass[ -]*boosted))?(?:\\s+(?:version|версия|audio|mix))?\\s*$");
    private static final Pattern PREFIX = Pattern.compile("(?iu)^(?:super |ultra )?("+ FAST+"|"+SLOW+"|"+MIX+"|"+TAG+")\\s*(?:[-—–|:]\\s*)");
    private static final Pattern TITLE_PAIR = Pattern.compile("(?iu)\\s+(?:x|х|vs\\.?|versus)\\s+|\\s*×\\s*");
    private static final Pattern MIX_PAIR = Pattern.compile("\\s+[&+/]\\s+");
    private static final Pattern CONJUNCTION = Pattern.compile("(?iu)\\s+и\\s+");
    private static final Pattern DASH = Pattern.compile("\\s*[–—|]\\s*|\\s+-\\s+");
    private static final Pattern COMPACT = Pattern.compile("^([^-]*\\p{L}{2})-(\\p{L}{2}[^-]*)$");
    private static final Pattern FASTER = word(FAST), SLOWER = word(SLOW), MASHUP = word(MIX), REMIX = word(EDIT), MOD = word(ALL);

    private static Pattern word(String options) {
        return Pattern.compile("(?iu)(?<![\\p{L}\\p{N}])(?:" + options + ")(?![\\p{L}\\p{N}])");
    }

    private static Pattern separator(String value, boolean mix) {
        if (!mix || TITLE_PAIR.matcher(value).find()) return TITLE_PAIR;
        return MIX_PAIR.matcher(value).find() ? MIX_PAIR : CONJUNCTION;
    }

    static LyricVersions parse(Query input) { return parse(input,false); }

    static LyricVersions parse(Query input, boolean repost) {
        String name = input.title();
        // Browsers sometimes turn "Song - Sped Up" into an inferred artist and title.
        boolean inferredSuffix = !input.unsplitTitle().isBlank() && TRAILING.matcher(" "+name).matches();
        boolean inferredPrefix = !input.unsplitTitle().isBlank() && PREFIX.matcher(input.unsplitTitle()).find();
        var tags = new StringBuilder();
        if (inferredPrefix) name = input.unsplitTitle();
        else if (inferredSuffix) {
            tags.append(' ').append(name);
            name = input.artist();
        }
        var prefix = PREFIX.matcher(name);
        if (prefix.find()) {
            tags.append(' ').append(prefix.group(1));
            name = name.substring(prefix.end()).strip();
        }
        name = BRACKET.matcher(name).replaceAll(match -> {
            if (!MOD.matcher(match.group(1)).find() && !RATE_LABEL.matcher(match.group(1)).find()) return java.util.regex.Matcher.quoteReplacement(match.group());
            tags.append(' ').append(match.group(1));
            return " ";
        }).strip().replaceAll("\\s+", " ");
        for (int i = 0; i < 3; i++) {
            var suffix = TRAILING.matcher(name);
            if (!suffix.find()) break;
            tags.append(' ').append(suffix.group());
            name = name.substring(0, suffix.start()).strip();
        }
        boolean mix = MASHUP.matcher(tags).find();
        boolean fast = FASTER.matcher(tags).find(), slow = SLOWER.matcher(tags).find();
        double speed = 0;
        var rate = RATE_LABEL.matcher(tags);
        if (rate.find()) {
            double value = Double.parseDouble(rate.group(1).replace(',','.').replaceAll("[^0-9.]",""));
            if (value >= .5 && value <= 2 && !rate.find()) {
                speed = value;
                fast |= speed>1;
                slow |= speed<1;
            }
        }
        Kind kind = mix ? Kind.MASHUP : REMIX.matcher(tags).find() || (fast && slow) ? Kind.EDIT
            : fast ? Kind.FASTER : slow ? Kind.SLOWER : !tags.isEmpty() ? Kind.TAGGED : Kind.ORIGINAL;

        String artist = inferredPrefix || inferredSuffix ? "" : input.artist();
        // An explicit cross or "vs" takes precedence over conjunctions inside band names.
        Pattern separator = separator(name,mix);
        boolean splitCredit = !input.unsplitTitle().isBlank() && !inferredPrefix && !inferredSuffix;
        // Keep the literal title for the first lookup. Only split an unspaced
        // hyphen on fallback, and require both halves in the catalog response.
        if (repost || artist.isBlank() || mix) {
            var tracks = separator.splitAsStream(name).map(track -> DASH.matcher(track).find() ? track
                : COMPACT.matcher(track).replaceFirst("$1 — $2")).toList();
            if (tracks.size()>1) {
                name=String.join(" × ",tracks);
                separator=TITLE_PAIR;
            } else if (!tracks.isEmpty()) name=tracks.getFirst();
        }
        // Distinguish "A x B - One x Two" from "A - One x B - Two".
        String[] pair = DASH.split(name, -1);
        if (pair.length == 2 && (!separator.matcher(name).find() || separator.matcher(pair[1]).find())) {
            artist = pair[0];
            name = pair[1];
            splitCredit = true;
        }
        String[] songs = separator.split(name);
        if (songs.length > 1) {
            String[] artists = separator(artist,true).split(artist);
            var parts = new ArrayList<Query>();
            for (int i = 0; i < Math.min(3, songs.length); i++) {
                String credit = artists.length == songs.length ? artists[i] : "";
                // The first artist may already have been extracted from a browser title.
                if (i == 0 && DASH.matcher(songs[1]).find() && !DASH.matcher(songs[0]).find()) credit = artist;
                Query song = LyricsSearch.query(credit, songs[i]);
                if (!song.title().isBlank() && !parts.contains(song)) parts.add(song);
            }
            return new LyricVersions(Kind.MASHUP, List.copyOf(parts),0,splitCredit || DASH.matcher(name).find());
        }
        if (name.isBlank() || (kind == Kind.ORIGINAL && name.equals(input.title()))) return new LyricVersions(Kind.ORIGINAL, List.of());
        return new LyricVersions(kind, List.of(new Query(artist, name)),speed,splitCredit);
    }

    long originalLength(long playingLength) {
        if (kind == Kind.MASHUP) return 0;
        return speed > 0 ? Math.round(playingLength * speed) : playingLength;
    }

    static String label(Query q) {
        return q.artist().isBlank() ? q.title() : q.artist() + " — " + q.title();
    }

    /** Never splice the clocks of different recordings or time a plain text by line count. */
    LyricsResult combine(List<Vocal> found, long length) {
        if (found.isEmpty()) return LyricsResult.EMPTY;
        Vocal first = found.getFirst();
        LyricsResult song = first.song();
        String timed = "";
        if (kind != Kind.MASHUP && !song.timed().isBlank() && length > 0 && song.durationMs() > 0) {
            double ratio = (double)length / song.durationMs();
            if (speed > 0) {
                // A short clip can carry the full song's speed tag. Only use it when the
                // projected original length agrees, otherwise leave manual cue alignment.
                long tolerance = Math.clamp(song.durationMs()/60,1000,4000);
                if (kind != Kind.EDIT && Math.abs(originalLength(length)-song.durationMs())<=tolerance)
                    timed = LrcTimeline.parse(song.timed()).retime(1.0/speed);
            } else if ((kind == Kind.FASTER && ratio >= .60 && ratio < 1) || (kind == Kind.SLOWER && ratio > 1 && ratio <= 1.65)) {
                timed = LrcTimeline.parse(song.timed()).retime(ratio);
            } else if (Math.abs(length - song.durationMs()) <= 5000 && Math.abs(1-ratio) <= .04) {
                timed = song.timed();
            }
            // A subsequent manual offset must retain the corrected tempo.
            if (!timed.isEmpty() && !timed.equals(song.timed())) found = List.of(new Vocal(first.label(),
                new LyricsResult(timed, song.plain(), song.source(), length)));
        }
        String source = (timed.isEmpty() ? "Вокал · " : "≈ ") + first.label();
        return new LyricsResult(timed, song.plain(), source, length, found);
    }
}
