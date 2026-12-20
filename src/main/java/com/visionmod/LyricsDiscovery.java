package com.visionmod;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.visionmod.LyricsSearch.Query;
import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import static java.util.concurrent.CompletableFuture.completedFuture;

/** Secondary sources for reposts. None receive the player's credentials or audio. */
record LyricsDiscovery(URI store, URI descriptions, URI russian) {
    static final LyricsDiscovery PUBLIC = new LyricsDiscovery(URI.create("https://itunes.apple.com"),
        URI.create("https://soundcloud.com"), URI.create("https://naizust.com"));

    private record Release(Query query, long delta, boolean credited) {}

    /** A store search supplies artist metadata, never lyrics. Check both fields, or
     * require an exact title and a unique close length before replacing an uploader. */
    static Query identify(String json, Query query, long duration, boolean allowUploader) {
        if (!(JsonParser.parseString(json) instanceof JsonObject root)
                || !(root.get("results") instanceof JsonArray rows)) return null;
        List<Release> matches = new ArrayList<>();
        String wanted=LyricsSearch.normalizedWords(LyricsSearch.latin(query.title()));
        for (int i=0; i<Math.min(100,rows.size()); i++) {
            if (!(rows.get(i) instanceof JsonObject row)) continue;
            String title=LyricsSearch.field(row,"trackName"), artist=LyricsSearch.field(row,"artistName");
            long ms=LyricsSearch.lengthMs(row,"trackTimeMillis",1);
            if (title.isBlank() || artist.isBlank() || title.length()>160 || artist.length()>160 || ms<=0) continue;
            long delta=Math.abs(ms-duration);
            boolean direct=!query.artist().isBlank() && LyricsSearch.matches(title,artist,query);
            String a=LyricsSearch.normalizedWords(LyricsSearch.latin(artist));
            String t=LyricsSearch.normalizedWords(LyricsSearch.latin(title));
            boolean joined=wanted.equals(a+" "+t) || wanted.equals(t+" "+a);
            if (!direct && !joined) {
                if (!allowUploader || duration<30_000 || delta>1500 || !LyricsSearch.matches(title,artist,new Query("",query.title()))) continue;
            } else if (duration>0 && delta>5000) continue;
            matches.add(new Release(new Query(artist,title),delta,direct || joined));
        }
        matches.sort(Comparator.comparing(Release::credited).reversed().thenComparingLong(Release::delta));
        if (matches.isEmpty()) return null;
        var best=matches.getFirst();
        for (Release other:matches) {
            // Millisecond precision distinguishes an actual file from a release
            // merely rounded to the same second. Keep near ties ambiguous.
            long margin=best.delta()<=80 ? 150 : 1500;
            if (other.credited()!=best.credited() || (duration>0 && other.delta()>best.delta()+margin)) break;
            if (!LyricsSearch.equivalent(other.query().artist(),best.query().artist())
                || !LyricsSearch.equivalent(other.query().title(),best.query().title())) return null;
        }
        return best.query();
    }

    private CompletableFuture<Query> credit(Query query, long duration, boolean allowUploader, LyricsHttp.Flight flight) {
        if (store==null || flight.cancelled() || query.title().length()<2 || query.title().isBlank()) return completedFuture(null);
        String term=allowUploader ? query.title() : (query.artist()+" "+query.title()).strip();
        String country=term.codePoints().anyMatch(c->Character.UnicodeScript.of(c)==Character.UnicodeScript.CYRILLIC)?"ru":"us";
        var uri=store.resolve("/search?country="+country+"&entity=song&limit=100&term="+LyricsHttp.encode(term));
        return LyricsHttp.get(uri,"",flight,768*1024)
            .thenApply(reply -> reply.code()==200 ? identify(reply.text(),query,duration,allowUploader) : null)
            .exceptionally(error -> null);
    }

    private static CompletableFuture<LyricsResult> retry(URI catalog, Query resolved, long duration, LyricsHttp.Flight flight) {
        if (flight.catalogBlocked() || flight.cancelled()) return completedFuture(LyricsResult.EMPTY);
        String fields="track_name="+LyricsHttp.encode(resolved.title())+"&artist_name="+LyricsHttp.encode(resolved.artist());
        return LyricsHttp.get(catalog.resolve("/api/search?"+fields),"",flight,2*1024*1024)
            .thenApply(reply -> flight.deniedCatalog(reply.code()) || reply.code()!=200 ? LyricsResult.EMPTY :
                LyricsSearch.selectResult(reply.text(),resolved,duration,"LRCLIB · "+LyricVersions.label(resolved)))
            .exceptionally(error -> LyricsResult.EMPTY);
    }

    CompletableFuture<LyricsResult> recover(URI catalog,Query query,long duration,String sourceUrl,
            boolean web,LyricVersions version,LyricsHttp.Flight flight) {
        if (flight.cancelled()) return completedFuture(LyricsResult.EMPTY);
        var description=SoundCloudLyrics.page(descriptions,sourceUrl,duration,flight).thenCompose(page -> {
            Query track=page.track();
            if (page.words().hasText() || track.title().isBlank() || track.artist().isBlank()
                    || track.equals(query) || version.kind()==LyricVersions.Kind.MASHUP)
                return completedFuture(page.words());
            // Some browsers provide only a slug and uploader. Verify the page's actual
            // title and author against the timed catalog before accepting that clock.
            return retry(catalog,track,duration,flight);
        }).exceptionally(e->LyricsResult.EMPTY);
        if (version.kind()==LyricVersions.Kind.MASHUP) return description;
        boolean derived=!version.parts().isEmpty();
        Query base=derived ? version.parts().getFirst() : query;
        boolean repost=web && !version.splitCredit() && base.unsplitTitle().isBlank();
        // Search the original when the page itself names both sides. A sped-up
        // or remixed upload cannot identify a singer from its duration alone.
        boolean useStore=(web || base.artist().isBlank()) && (version.kind()==LyricVersions.Kind.ORIGINAL
            || version.kind()==LyricVersions.Kind.TAGGED || version.speed()>0);
        var info=useStore ? credit(base,version.originalLength(duration),repost || base.artist().isBlank(),flight)
            : CompletableFuture.<Query>completedFuture(null);
        var byCredit=info.thenCompose(found -> {
            if (flight.cancelled()) return completedFuture(LyricsResult.EMPTY);
            Query target=found!=null ? found : base;
            boolean different=found!=null && !found.equals(base);
            var retry=different ? retry(catalog,found,version.originalLength(duration),flight)
                : completedFuture(LyricsResult.EMPTY);
            return retry.thenCompose(words -> {
                if (words.hasText()) {
                    if (!derived) return completedFuture(words);
                    return completedFuture(version.combine(List.of(new LyricsResult.Vocal(LyricVersions.label(target),words)),duration));
                }
                return NaizustLyrics.fetch(russian,target,flight);
            });
        }).exceptionally(error -> LyricsResult.EMPTY);
        return description.thenCombine(byCredit,(sc,catalogue) ->
            !sc.timed().isBlank() || (sc.hasText() && catalogue.timed().isBlank()) ? sc : catalogue);
    }
}
