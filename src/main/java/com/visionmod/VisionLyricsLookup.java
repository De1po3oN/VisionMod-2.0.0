package com.visionmod;

import com.google.gson.*;
import net.minecraft.client.Minecraft;
import java.io.IOException;
import java.net.URI;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** Multiple bounded providers; real timestamps are preferred over plain words. */
public final class VisionLyricsLookup {
    private static final URI SERVICE=URI.create("https://lrclib.net"),YANDEX=URI.create("https://api.music.yandex.net"),PLAIN=URI.create("https://api.lyrics.ovh");
    private static final URI NETEASE=URI.create("https://music.163.com");
    private static final Map<String,LyricsResult> CACHE=new LinkedHashMap<>();
    // Only explicit cue selections are recalled. Their lifetime is bounded by the lyric cache.
    private record Choice(String resultKey,LyricsSearch.Query query,VisionLyricsSource.VocalChoice vocal) {}
    private static final Map<String,Choice> choices=new HashMap<>();
    private static String appliedKey="",status="";
    private static boolean pending;
    private static LyricsSearch.Query override;
    private static long retryAt;
    private static int generation;
    private static CompletableFuture<LyricsResult> inFlight;
    private VisionLyricsLookup(){}
    public static String status(){return status;}
    public static void trackChanged(){
        generation++;if(inFlight!=null)inFlight.cancel(true);
        override=null;inFlight=null;pending=false;appliedKey="";status="";retryAt=0;
    }
    static void durationChanged() {
        if (!appliedKey.isEmpty()) {
            VisionLyricsSource.setMediaLyrics(VisionLyricsSource.artist(), VisionLyricsSource.title(), LyricsResult.EMPTY);
        }
        trackChanged();
    }
    public static void clear(){trackChanged();}
    public static void clearCache(){choices.clear();CACHE.clear();trackChanged();}
    private static String recordingKey(){
        String key=VisionLyricsSource.artist()+"\n"+VisionLyricsSource.title()+"\n"+VisionLyricsSource.durationMs();
        String id=YandexLyricsClient.trackId(VisionLyricsSource.sourceUrl());
        if (!id.isBlank()) key+="\n"+id;
        if (VisionLyricsSource.soundCloudTrack()) key+="\n"+VisionLyricsSource.trackLocation();
        else if (VisionLyricsSource.browserTrack()) key+="\nbrowser";
        return key;
    }
    static void remember(VisionLyricsSource.VocalChoice selection) {
        if (appliedKey.isEmpty() || !CACHE.containsKey(appliedKey)) return;
        if (selection==null) choices.remove(recordingKey());
        else choices.put(recordingKey(),new Choice(appliedKey,override,selection));
    }
    static boolean manualSearch() { return override != null; }
    static LyricsSearch.Query searchInput(String name) {
        name=name.strip();
        if (name.isBlank() || name.length()>2048) return null;
        if (name.matches("(?i)(?:[a-z0-9-]+\\.)*soundcloud\\.com/.*")) name="https://"+name;
        String path=SystemMediaTrack.soundCloudPath(name);
        if (!path.isEmpty()) return new LyricsSearch.Query("","https://soundcloud.com"+path);
        if (name.length()>140 || name.contains("://") || name.toLowerCase(Locale.ROOT).contains("soundcloud.com/")) return null;
        var q=LyricsSearch.query("",name);
        return q.title().isBlank() ? null : q;
    }
    static boolean searchOriginal(String name) {
        if (!VisionLyricsSource.mediaConnected()) return false;
        var q=searchInput(name);
        if (q==null) return false;
        trackChanged();
        override = q;
        VisionLyricsSource.setMediaLyrics(VisionLyricsSource.artist(),VisionLyricsSource.title(),LyricsResult.EMPTY);
        tick();
        return true;
    }
    static void automaticSearch() {
        choices.remove(recordingKey());
        trackChanged();
        VisionLyricsSource.setAdvanceMs(0);
        VisionLyricsSource.setMediaLyrics(VisionLyricsSource.artist(), VisionLyricsSource.title(), LyricsResult.EMPTY);
        tick();
    }
    public static void tick(){
        if(!VisionLyricsSource.mediaConnected())return;
        String artist=VisionLyricsSource.artist(),title=VisionLyricsSource.title();
        long duration=VisionLyricsSource.durationMs();
        String key=recordingKey();
        var saved=choices.get(key);
        if (saved!=null && override==null && CACHE.containsKey(saved.resultKey())) override=saved.query();
        if (override != null) key += "\noriginal:" + LyricVersions.label(override);
        final String cacheKey=key;
        if(CACHE.containsKey(key)){
            if(!key.equals(appliedKey)){
                VisionLyricsSource.setMediaLyrics(artist,title,CACHE.get(key));
                if(saved!=null && key.equals(saved.resultKey())) VisionLyricsSource.restoreVocal(saved.vocal());
            }
            appliedKey=key;status=VisionLyricsSource.status();return;
        }
        long now=System.nanoTime();if(pending||now<retryAt)return;
        retryAt=now+15_000_000_000L;pending=true;status="Ищем текст и сверяем версию трека…";
        final int current=generation;
        inFlight = override == null
            ? searchPublic(LyricsSearch.query(artist,title),duration,YandexMusicAccess.token(),
                VisionLyricsSource.sourceUrl(),VisionLyricsSource.soundCloudTrack(),VisionLyricsSource.browserTrack())
            : searchPublic(override,SystemMediaTrack.soundCloudPath(override.title()).isEmpty()?0:duration,
                YandexMusicAccess.token(),"",false,false);
        inFlight.whenComplete((lyrics,error)->Minecraft.getInstance().execute(()->{
            if(current!=generation)return;
            pending=false;inFlight=null;
            if(error!=null){status="Источники текстов недоступны · повторим автоматически";return;}
            if(!lyrics.hasText() && !lyrics.needsChoice()){
                status="Текст не найден · уточни название в разделе «Поиск»";
                retryAt=System.nanoTime()+60_000_000_000L;return;
            }
            LyricsResult found = lyrics.rankChoices(duration);
            if (override != null && lyrics.vocals().isEmpty()) {
                var vocal = new LyricsResult.Vocal(LyricVersions.label(override), lyrics);
                found = new LyricVersions(LyricVersions.Kind.EDIT,List.of(override)).combine(List.of(vocal),duration);
            }
            if(CACHE.size()>=24){
                var evicted=CACHE.keySet().iterator().next();
                CACHE.remove(evicted);
                choices.values().removeIf(choice -> evicted.equals(choice.resultKey()));
            }
            CACHE.put(cacheKey,found);
            if(artist.equals(VisionLyricsSource.artist())&&title.equals(VisionLyricsSource.title())){
                VisionLyricsSource.setMediaLyrics(artist,title,found);appliedKey=cacheKey;status=VisionLyricsSource.status();
            }
        }));
    }
    /** Compatibility probe for the timed public catalog, without credentials. */
    public static CompletableFuture<String> fetch(URI service,LyricsSearch.Query query,long duration){
        LyricsHttp.Flight flight=new LyricsHttp.Flight();var result=new CompletableFuture<String>();
        result.whenComplete((value,error)->flight.cancel());
        lookup(service, null, null, null, query, duration, "", "", false, false, null, flight)
            .whenComplete((lyrics,error)->{if(error!=null)result.completeExceptionally(error);else result.complete(lyrics.timed());});
        return result;
    }
    static CompletableFuture<LyricsResult> fetchAll(URI catalog,URI yandex,URI plain,LyricsSearch.Query query,long duration,String token){
        return fetchAll(catalog,yandex,plain,query,duration,token,"");
    }
    static CompletableFuture<LyricsResult> fetchAll(URI catalog,URI yandex,URI plain,LyricsSearch.Query query,long duration,String token,String sourceUrl){
        return fetchAll(catalog,yandex,plain,null,query,duration,token,sourceUrl,!SystemMediaTrack.soundCloudPath(sourceUrl).isBlank());
    }
    static CompletableFuture<LyricsResult> fetchAll(URI catalog,URI yandex,URI plain,URI alternate,
            LyricsSearch.Query query,long duration,String token,String sourceUrl,boolean soundCloud) {
        return fetchAll(catalog,yandex,plain,alternate,query,duration,token,sourceUrl,soundCloud,false,null);
    }

    static CompletableFuture<LyricsResult> searchPublic(LyricsSearch.Query query,long duration,String token,
            String sourceUrl,boolean soundCloud,boolean browser) {
        return fetchAll(SERVICE,YANDEX,PLAIN,NETEASE,query,duration,token,sourceUrl,soundCloud,browser,LyricsDiscovery.PUBLIC);
    }

    static CompletableFuture<LyricsResult> fetchAll(URI catalog,URI yandex,URI plain,URI alternate,
            LyricsSearch.Query query,long duration,String token,String sourceUrl,boolean soundCloud,
            boolean browser,LyricsDiscovery discovery) {
        if(query.title().isBlank())return CompletableFuture.completedFuture(LyricsResult.EMPTY);
        LyricsHttp.Flight flight=new LyricsHttp.Flight();var result=new CompletableFuture<LyricsResult>();
        result.whenComplete((value,error)->flight.cancel());
        CompletableFuture<LyricsResult> search;
        if (discovery!=null && query.artist().isBlank() && !SystemMediaTrack.soundCloudPath(query.title()).isEmpty()) {
            // A pasted link is a public page, never a search term. Share one deadline
            // and one cancellation scope with the lookup for the resolved track.
            search=SoundCloudLyrics.page(discovery.descriptions(),query.title(),duration,flight).thenCompose(page -> {
                if (flight.cancelled() || page.track().title().isBlank())
                    return CompletableFuture.completedFuture(page.words());
                if (!page.words().timed().isBlank())
                    return CompletableFuture.completedFuture(withCredit(page.words(),page.track()));
                return lookup(catalog,yandex,plain,alternate,page.track(),duration,token,"",true,false,discovery,flight)
                    .handle((match,problem) -> {
                        if (page.words().hasText() && (match==null || match.timed().isBlank()))
                            return withCredit(page.words(),page.track());
                        if (problem!=null) throw new CompletionException(problem);
                        return withCredit(match,page.track());
                    });
            });
        } else {
            search=lookup(catalog, yandex, plain, alternate, query, duration, token, sourceUrl, soundCloud, browser, discovery, flight);
        }
        search.whenComplete((lyrics,error)->{
                if (error != null) result.completeExceptionally(error);
                else result.complete(lyrics);
            });
        return result;
    }

    private static LyricsResult withCredit(LyricsResult words, LyricsSearch.Query track) {
        if (!words.hasText() || !words.vocals().isEmpty()) return words;
        var vocal=new LyricsResult.Vocal(LyricVersions.label(track),words);
        return new LyricsResult(words.timed(),words.plain(),words.source(),words.durationMs(),List.of(vocal));
    }

    private static CompletableFuture<LyricsResult> lookup(URI catalog, URI yandex, URI plain, URI alternate, LyricsSearch.Query query,
            long duration, String token, String sourceUrl, boolean soundCloud, boolean browser, LyricsDiscovery discovery, LyricsHttp.Flight flight) {
        var result = new CompletableFuture<LyricsResult>();
        var versions = LyricVersions.parse(query,soundCloud || browser);
        var best=new AtomicReference<>(LyricsResult.EMPTY);var remaining=new AtomicInteger(2);var failed=new AtomicBoolean();
        // Start the backup immediately on a miss or after a slow primary response.
        // A single gate prevents duplicate lookups if the timeout races the final response.
        var startBackup=new CompletableFuture<Void>();
        var backup=startBackup.thenCompose(ignored -> NetEaseLyrics.fetch(alternate,query,duration,soundCloud,false,flight))
            .exceptionally(problem -> { failed.set(true); return LyricsResult.EMPTY; });
        if (alternate!=null) {
            startBackup.completeOnTimeout(null,2200,TimeUnit.MILLISECONDS);
            backup.thenAccept(extra -> {
                if (!flight.cancelled() && !extra.timed().isBlank()) result.complete(extra);
            });
        }
        result.whenComplete((words,error) -> startBackup.cancel(false));
        java.util.function.BiConsumer<LyricsResult,Throwable> accept=(lyrics,error)->{
            if(result.isDone() || flight.cancelled())return;
            if(error!=null)failed.set(true);
            if (lyrics!=null && lyrics.needsChoice() && versions.parts().isEmpty()
                    && query.artist().isBlank() && duration==0 && YandexLyricsClient.trackId(sourceUrl).isBlank()) {
                // A title-only search returned multiple singers. Do not let a second
                // catalog pick its own first hit and hide the user's options.
                result.complete(lyrics);
                return;
            }
            if (lyrics!=null && lyrics.hasText()) {
                if (!lyrics.timed().isBlank()) { result.complete(lyrics); return; }
                best.updateAndGet(old -> old.hasText() ? old : lyrics);
            } else if (lyrics!=null && lyrics.needsChoice()) {
                best.compareAndSet(LyricsResult.EMPTY,lyrics);
            }
            if(remaining.decrementAndGet()!=0||result.isDone())return;
            if (flight.cancelled()) return;
            // Keep trustworthy words if the secondary catalog is down. Its timed entry
            // can improve a plain-only match, but cannot displace a timed first choice.
            startBackup.complete(null);
            // After a miss, start verification before a slow plain-text provider can use
            // up the remaining deadline. Only the authenticated Yandex client gets a token.
            var recovery=discovery==null || best.get().hasText()
                ? CompletableFuture.completedFuture(LyricsResult.EMPTY)
                : discovery.recover(catalog,query,duration,sourceUrl,soundCloud || browser,versions,flight)
                    .exceptionally(ignored -> LyricsResult.EMPTY);
            recovery.thenAccept(extra -> {
                if (!flight.cancelled() && !extra.timed().isBlank()) result.complete(extra);
            });
            var fallback=backup.thenCompose(extra -> {
                    if (!extra.timed().isBlank()) return CompletableFuture.completedFuture(extra);
                    if (best.get().hasText()) return CompletableFuture.completedFuture(best.get());
                    if (extra.hasText()) return CompletableFuture.completedFuture(extra);
                    if (best.get().needsChoice() && versions.parts().isEmpty())
                        return CompletableFuture.completedFuture(best.get());
                    if (flight.cancelled()) return CompletableFuture.failedFuture(new CancellationException());
                    return versions.parts().isEmpty() ? plainWords(plain,query,flight)
                        : originals(catalog,yandex,plain,alternate,versions,duration,token,flight,soundCloud);
                }).exceptionally(problem -> {failed.set(true);return LyricsResult.EMPTY;});
            fallback.thenAccept(words -> {
                if (flight.cancelled() || result.isDone()) return;
                if (!words.timed().isBlank() || (words.hasText() && !words.vocals().isEmpty())) {
                    result.complete(words);
                    return;
                }
                recovery.thenAccept(extra -> {
                    if (extra.hasText() || extra.needsChoice()) result.complete(extra);
                    else if (!words.hasText() && !words.needsChoice() && failed.get()) result.completeExceptionally(new IOException("Lyrics providers unavailable"));
                    else result.complete(words);
                });
            });
        };
        // An exact recording ID or Cyrillic metadata merits a short preference window
        // for Yandex timestamps. Keep the parallel fallback bounded on slow connections.
        boolean prefer=!token.isBlank() && (!YandexLyricsClient.trackId(sourceUrl).isBlank() ||
            (query.artist()+query.title()).codePoints().anyMatch(c->Character.UnicodeScript.of(c)==Character.UnicodeScript.CYRILLIC));
        var priority=new CompletableFuture<Void>();
        if(!prefer)priority.complete(null);
        var requests = catalogRequests(catalog,query,duration,soundCloud,browser);
        // Reserve the rest of this lookup's network budget for the original(s).
        if (!versions.parts().isEmpty() && requests.size() > 2)
            requests = List.of(requests.getFirst(), new CatalogRequest(catalog.resolve("/api/search?q=" + LyricsHttp.encode(query.title())), query, true, soundCloud));
        boolean preview=discovery!=null && (soundCloud || browser) && versions.parts().isEmpty()
            && query.unsplitTitle().isBlank() && !query.artist().isBlank();
        var other=catalog(requests,duration,flight,0,LyricsResult.EMPTY,null,preview);
        YandexLyricsClient.fetch(yandex,query,duration,token,flight,sourceUrl).whenComplete((value,error)->{
            accept.accept(value,error);
            priority.complete(null);
        });
        other.whenComplete((value,error)->{
            if(value!=null && !value.timed().isBlank() && !priority.isDone())
                priority.completeOnTimeout(null,1200,TimeUnit.MILLISECONDS).thenRun(()->accept.accept(value,error));
            else accept.accept(value,error);
        });
        return result;
    }
    private static CompletableFuture<LyricsResult> plainWords(URI plain, LyricsSearch.Query query, LyricsHttp.Flight flight) {
        if (query.artist().isBlank() || plain == null) return CompletableFuture.completedFuture(LyricsResult.EMPTY);
        URI uri=plain.resolve("/v1/"+LyricsHttp.encode(query.artist()).replace("+","%20")+"/"+LyricsHttp.encode(query.title()).replace("+","%20"));
        return LyricsHttp.get(uri, "", flight).thenApply(reply -> {
            if (reply.code() == 404) return LyricsResult.EMPTY;
            if (reply.code() != 200) throw new CompletionException(new IOException("Plain lyrics HTTP " + reply.code()));
            var doc=JsonParser.parseString(reply.text()).getAsJsonObject();
            return new LyricsResult("", doc.has("lyrics") ? doc.get("lyrics").getAsString() : "", "lyrics.ovh");
        });
    }

    private static CompletableFuture<LyricsResult> originals(URI catalog, URI yandex, URI plain, URI alternate, LyricVersions versions,
            long duration, String token, LyricsHttp.Flight flight, boolean soundCloud) {
        var lookups = new ArrayList<CompletableFuture<LyricsResult>>();
        for (var component : versions.parts()) {
            long length = versions.originalLength(duration);
            boolean inferred = versions.splitCredit() && !component.artist().isBlank();
            var part = inferred ? new LyricsSearch.Query(component.artist(),component.title(),LyricVersions.label(component)) : component;
            // Once a title supplies both fields, the performer is no longer an uploader guess.
            boolean repost = soundCloud && !inferred;
            var original = originalCatalog(catalog, part, versions, duration, flight, false, repost)
                .exceptionally(error -> LyricsResult.EMPTY)
                .thenCompose(found -> {
                    if (flight.cancelled() || found.needsChoice() ||
                            (!found.vocals().isEmpty() && !found.vocals().getFirst().song().timed().isBlank()))
                        return CompletableFuture.completedFuture(found);
                    // A mashup's own Yandex track ID is never the ID of its components.
                    return YandexLyricsClient.fetch(yandex,part,0,token,flight)
                        .exceptionally(error -> LyricsResult.EMPTY)
                        .thenCompose(ya -> {
                            if (!ya.timed().isBlank()) return CompletableFuture.completedFuture(ya);
                            return NetEaseLyrics.fetch(alternate,part,length,repost,true,flight)
                                .exceptionally(error -> LyricsResult.EMPTY)
                                .thenCompose(other -> {
                                    if (other.hasText()) return CompletableFuture.completedFuture(other);
                                    if (found.hasText() || ya.hasText()) return CompletableFuture.completedFuture(ya);
                                    return plainWords(plain,part,flight);
                                });
                        }).thenApply(song -> {
                            if (!song.hasText() || (found.hasText() && song.timed().isBlank())) return found;
                            var vocal=new LyricsResult.Vocal(LyricVersions.label(part),song);
                            return versions.combine(List.of(vocal),duration);
                        });
                });
            lookups.add(original);
        }
        if (lookups.size()==1) return lookups.getFirst();
        return CompletableFuture.allOf(lookups.toArray(CompletableFuture[]::new)).handle((done, error) -> {
            var found = lookups.stream().filter(f -> !f.isCompletedExceptionally()).map(CompletableFuture::join)
                .flatMap(item -> item.vocals().stream()).toList();
            if (found.isEmpty() && error != null) throw new CompletionException(error);
            return versions.combine(found, duration);
        });
    }

    private static CompletableFuture<LyricsResult> originalCatalog(URI catalog, LyricsSearch.Query part, LyricVersions versions,
            long duration, LyricsHttp.Flight flight, boolean structured, boolean soundCloud) {
        if (flight.catalogBlocked() || flight.cancelled()) return CompletableFuture.completedFuture(LyricsResult.EMPTY);
        String title = LyricsHttp.encode(part.title());
        String params = "q=" + title;
        if (!part.unsplitTitle().isBlank()) {
            if (!structured) params = "q=" + LyricsHttp.encode(part.artist()+" "+part.title());
        } else if (structured) {
            params = "track_name=" + title + "&artist_name=" + LyricsHttp.encode(part.artist());
        }
        return LyricsHttp.get(catalog.resolve("/api/search?" + params), "", flight, 2 * 1024 * 1024).thenCompose(reply -> {
            if (flight.deniedCatalog(reply.code())) return CompletableFuture.completedFuture(LyricsResult.EMPTY);
            var found = reply.code()==200 ? LyricsSearch.editedRecording(reply.text(),part,versions,duration,soundCloud && !structured)
                : LyricsResult.EMPTY;
            if (found.hasText() || found.needsChoice() || part.artist().isBlank()) return CompletableFuture.completedFuture(found);
            if (structured) {
                if (part.unsplitTitle().isBlank() || flight.cancelled() || flight.catalogBlocked()
                        || versions.kind()==LyricVersions.Kind.MASHUP) return CompletableFuture.completedFuture(found);
                // Reversed credits and misspelled stage names may hide the recording
                // in combined search. Still require both fields in the response.
                URI reverse=catalog.resolve("/api/search?q="+LyricsHttp.encode(part.artist()));
                return LyricsHttp.get(reverse,"",flight,2*1024*1024).thenApply(other ->
                    !flight.deniedCatalog(other.code()) && other.code()==200
                        ? LyricsSearch.editedRecording(other.text(),part,versions,duration,false) : LyricsResult.EMPTY);
            }
            return originalCatalog(catalog,part,versions,duration,flight,true,soundCloud);
        });
    }

    private record CatalogRequest(URI uri, LyricsSearch.Query validation, boolean fullTitle, boolean soundCloud) {
        CatalogRequest(URI uri, LyricsSearch.Query validation) { this(uri, validation, false, false); }
    }
    private record Attempt(LyricsResult lyrics, Throwable failure, boolean stop) {}

    private static List<CatalogRequest> catalogRequests(URI service, LyricsSearch.Query query, long duration, boolean soundCloud, boolean browser) {
        var requests = new LinkedHashSet<CatalogRequest>();
        String artist = LyricsHttp.encode(query.artist());
        String title = LyricsHttp.encode(query.title());
        String fields = "track_name=" + title + "&artist_name=";
        if (!artist.isBlank()) {
            String length = duration > 0 ? "&duration=" + duration / 1000.0 : "";
            // The /get endpoint can spend several seconds resolving a non-existent
            // uploader credit. On web sessions search indexed records first.
            if (!soundCloud && !browser)
                requests.add(new CatalogRequest(service.resolve("/api/get?" + fields + artist + length), query));
            requests.add(new CatalogRequest(service.resolve("/api/search?" + fields + artist), query));
            if (soundCloud || browser)
                requests.add(new CatalogRequest(service.resolve("/api/search?q=" + title), query, true, soundCloud));
            String primary = LyricsSearch.primaryArtistName(query.artist());
            if (!primary.isBlank() && !primary.equals(query.artist())) {
                requests.add(new CatalogRequest(service.resolve("/api/search?" + fields + LyricsHttp.encode(primary)), query));
            }
            if (soundCloud || browser) requests.add(new CatalogRequest(service.resolve("/api/get?" + fields + artist + length), query));
            else requests.add(new CatalogRequest(service.resolve("/api/search?q=" + LyricsHttp.encode(query.artist() + " " + query.title())), query));
        }
        requests.add(new CatalogRequest(service.resolve("/api/search?q=" + title), query, true, soundCloud));
        String combined = (query.artist() + " " + query.title()).strip();
        String transliterated = LyricsSearch.latin(combined);
        if (!transliterated.equalsIgnoreCase(combined)) {
            requests.add(new CatalogRequest(service.resolve("/api/search?q="+LyricsHttp.encode(transliterated)),query,true,soundCloud));
        }
        if (!query.unsplitTitle().isBlank()) {
            // Some browsers expose "Song — Artist" without a separate artist field.
            // Only reverse inferred credits, and validate both fields and duration.
            var reverse = new LyricsSearch.Query(query.title(), query.artist());
            requests.add(new CatalogRequest(service.resolve("/api/search?track_name=" + artist + "&artist_name=" + title), reverse));
            // A dash might be part of the real title rather than an artist separator.
            var unsplit = new LyricsSearch.Query("", query.unsplitTitle());
            requests.add(new CatalogRequest(service.resolve("/api/search?q=" + LyricsHttp.encode(unsplit.title())), unsplit));
        }
        return List.copyOf(requests);
    }

    private static CompletableFuture<LyricsResult> catalog(List<CatalogRequest> requests, long duration,
            LyricsHttp.Flight flight, int index, LyricsResult best, Throwable failure, boolean preview) {
        if (flight.cancelled()) return CompletableFuture.failedFuture(new CancellationException());
        if (index >= requests.size() || flight.remainingNanos() < TimeUnit.SECONDS.toNanos(9)) return finish(best, failure);

        CatalogRequest request = requests.get(index);
        // Search returns a list of complete songs, each with plain and synced text.
        int maxBytes = "/api/search".equals(request.uri().getPath()) ? 2 * 1024 * 1024 : 200_000;
        return LyricsHttp.get(request.uri(), "", flight, maxBytes).handle((reply, error) -> {
            if (error != null) return new Attempt(LyricsResult.EMPTY, error, false);
            if (reply.code() == 404) return new Attempt(LyricsResult.EMPTY, null, false);
            if (reply.code() != 200) {
                boolean denied = flight.deniedCatalog(reply.code());
                return new Attempt(LyricsResult.EMPTY, new IOException("Lyrics HTTP " + reply.code()), denied);
            }
            try {
                return new Attempt(LyricsSearch.selectRecording(reply.text(), request.validation(), duration, request.fullTitle(), request.soundCloud(),preview), null, false);
            } catch (RuntimeException malformedReply) {
                return new Attempt(LyricsResult.EMPTY, malformedReply, false);
            }
        }).thenCompose(attempt -> {
            if (flight.cancelled()) return CompletableFuture.failedFuture(new CancellationException());
            if (!attempt.lyrics().timed().isBlank() || (attempt.lyrics().needsChoice() && !best.hasText()))
                return CompletableFuture.completedFuture(attempt.lyrics());
            LyricsResult next = best.hasText() ? best : attempt.lyrics();
            Throwable nextFailure = attempt.failure() == null ? failure : attempt.failure();
            if (attempt.stop()) return finish(next, nextFailure);
            return catalog(requests, duration, flight, index + 1, next, nextFailure, preview);
        });
    }

    private static CompletableFuture<LyricsResult> finish(LyricsResult best, Throwable failure) {
        return best.hasText() || failure == null ? CompletableFuture.completedFuture(best) : CompletableFuture.failedFuture(failure);
    }
}
