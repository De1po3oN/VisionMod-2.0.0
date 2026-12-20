package com.visionmod;

import net.fabricmc.loader.api.FabricLoader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** System media playback is authoritative; local LRC is an optional offline fallback. */
public final class VisionLyricsSource {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("visionmod/lyrics.lrc");
    private static LrcTimeline timeline = LrcTimeline.EMPTY, mediaLines = LrcTimeline.EMPTY;
    private static long lastPollNanos, loadedStamp = Long.MIN_VALUE, startedAt = System.nanoTime();
    private static String mediaArtist = "", mediaTitle = "", mediaProvider = "";
    private static long mediaReceivedNanos;
    private static final MediaClock clock=new MediaClock();
    private static long recording;
    private static long mediaDurationMs;
    private static boolean mediaPaused,mediaPositionKnown=true;
    private static java.util.List<String> plainLines=java.util.List.of();
    private static int plainIndex;
    private static List<LyricsResult.Vocal> vocals = List.of();
    private static int vocalIndex;
    private static boolean automaticPlain;
    private record Anchor(long player,long cue) {}
    /** Consecutive marks describe individual sections of a tempo-changing edit. */
    private static final class Alignment {
        private final java.util.ArrayList<Anchor> marks=new java.util.ArrayList<>();
        Alignment(long player,long cue){marks.add(new Anchor(player,cue));}
        double append(long player,long cue){
            var last=marks.getLast();
            long elapsed=player-last.player;
            if(elapsed<8000)return 0;
            double tempo=(cue-last.cue)/(double)elapsed;
            if(tempo<.5 || tempo>2)return 0;
            marks.add(new Anchor(player,cue));
            return tempo;
        }
        long at(long position){
            Anchor first=marks.getFirst();
            if(marks.size()==1)return first.cue+(position-first.player);
            int lo=0,hi=marks.size()-1;
            while(hi-lo>1){
                int mid=(lo+hi)>>>1;
                if(marks.get(mid).player<=position)lo=mid;
                else hi=mid;
            }
            Anchor a=marks.get(lo),b=marks.get(hi);
            return a.cue+Math.round((position-a.player)*(double)(b.cue-a.cue)/(b.player-a.player));
        }
    }
    // Tempo refinement appends to this same alignment while the recording is cached.
    record VocalChoice(int index,Alignment alignment) {}
    private static Alignment alignment;
    static void restoreVocal(VocalChoice choice) {
        if (choice.index()<0 || choice.index()>=vocals.size() || hasImport() || manualClock) return;
        var vocal=vocals.get(choice.index());
        var cues=LrcTimeline.parse(vocal.song().timed());
        if (!cues.hasWords()) return;
        mediaLines=cues;
        plainLines=cues.vocalLines().stream().map(LrcTimeline.Line::text).toList();
        plainIndex=0;
        vocalIndex=choice.index();
        alignment=choice.alignment();
        lyricProvider="Сохранённая привязка · "+vocal.label();
    }
    static boolean anchored(int index) { return alignment != null && vocalIndex == index; }
    private static int advanceMs;
    public static int advanceMs() { return advanceMs; }
    public static void setAdvanceMs(int value) { advanceMs = Math.clamp(value, -5000, 5000); }
    private static String lyricProvider="";
    private static String mediaUrl="";
    private static boolean soundCloud, browser;
    private record TrackIdentity(String provider, String artist, String title, String location) {}
    private static TrackIdentity lastTrack;
    private static LrcTimeline importedTimeline = LrcTimeline.EMPTY;
    private static List<String> importedWords = List.of();
    private static long manualPositionMs, manualStartedAt;
    private static boolean manualClock, manualPlaying;
    private VisionLyricsSource() {}

    public static String fileLocation() { return FILE.toString(); }
    // Stop presenting a stale song after a native reader disconnects.
    public static boolean mediaConnected() {
        return !mediaTitle.isBlank() && System.nanoTime() - mediaReceivedNanos < 10_000_000_000L;
    }
    public static boolean active() { return mediaConnected() || hasImport() || !timeline.isEmpty(); }
    public static String status() {
        if (manualClock) return manualPlaying ? "Ручной отсчёт идёт" : "Ручной отсчёт на паузе";
        if (hasImport()) {
            if (plainMode()) return "Вставленный текст · строка "+(plainIndex+1)+"/"+plainLineCount();
            return "Вставленный LRC · позиция плеера";
        }
        if (mediaConnected()) {
            if (!vocals.isEmpty() && plainLines.isEmpty() && mediaLines.isEmpty()) return lyricProvider;
            if (plainMode() && mediaPositionKnown && !vocals.isEmpty() && !vocals.get(vocalIndex).song().timed().isBlank())
                return "Привяжи строку в «Поиске» · " + vocals.get(vocalIndex).label();
            if(plainMode())return (mediaPositionKnown?"Без таймкодов":"Плеер не передаёт позицию")+" · строка "+(plainIndex+1)+"/"+plainLines.size()+" · "+lyricProvider;
            if ((alignment != null || lyricProvider.startsWith("≈ ")) && !mediaLines.isEmpty() && mediaPositionKnown)
                return (mediaPaused ? "Пауза · " : "") + lyricProvider;
            return !mediaPositionKnown?"Плеер не передаёт позицию песни":mediaLines.isEmpty()&&timeline.isEmpty()?"Трек подключён · ищем слова":
                (mediaPaused?"Пауза":"Строки синхронизированы")+(mediaLines.isEmpty()&&!timeline.isEmpty()?" · локальный LRC":lyricProvider.isEmpty()?"":" · "+lyricProvider);
        }
        return !timeline.isEmpty() ? "Локальный LRC" : "Включи музыку в браузере";
    }
    public static String trackLabel() { return mediaTitle + (mediaArtist.isBlank() ? "" : " — " + mediaArtist); }
    public static String artist() { return mediaArtist; }
    public static String title() { return mediaTitle; }
    public static long durationMs(){return mediaDurationMs;}
    public static String sourceUrl(){return mediaUrl;}
    static String trackLocation() { return lastTrack == null ? "" : lastTrack.location(); }
    static boolean browserTrack() { return browser; }
    static boolean soundCloudTrack() { return soundCloud; }
    public static boolean positionKnown(){return mediaPositionKnown;}
    public static void receiveMediaTrack(String provider, String artist, String title, long positionMs, boolean paused) {
        receiveMediaTrack(new SystemMediaTrack(provider,title,artist,positionMs,paused),System.nanoTime());
    }
    public static void receiveMediaTrack(SystemMediaTrack track,long observedNanos){
        String yandexId = YandexLyricsClient.trackId(track.sourceUrl());
        String sc = track.soundCloudPath();
        String location = !yandexId.isEmpty() ? "yandex:" + yandexId :
            !sc.isEmpty() ? "soundcloud:" + sc : track.sourceUrl();
        var identity = new TrackIdentity(track.provider(), track.artist(), track.title(), location);
        boolean changed = !identity.equals(lastTrack) || mediaTitle.isEmpty();
        if (lastTrack != null && !identity.equals(lastTrack)) clearImport();
        lastTrack = identity;
        boolean nextCloud=track.isSoundCloud(), nextBrowser=track.isBrowser();
        changed |= soundCloud!=nextCloud || browser!=nextBrowser;
        soundCloud = nextCloud;
        browser = nextBrowser;
        mediaArtist=track.artist();mediaTitle=track.title();mediaProvider=track.provider();mediaUrl=track.sourceUrl();
        long sample=Math.min(observedNanos,System.nanoTime());
        boolean continuous=!changed && !mediaPaused && !track.paused() && mediaPositionKnown && track.positionKnown();
        clock.observe(track.positionMs(),sample,track.playbackRate(),continuous);
        mediaPaused=track.paused();
        // Ignore missing samples and rounding jitter, but revalidate a provisional lookup
        // as soon as the player identifies the length of this recording.
        boolean refined = !changed && track.durationMs() > 0 &&
            (mediaDurationMs == 0 || Math.abs(mediaDurationMs - track.durationMs()) >= 1000);
        if (changed || refined) mediaDurationMs = track.durationMs();
        if (refined) VisionLyricsLookup.durationChanged();
        mediaPositionKnown=track.positionKnown();
        mediaReceivedNanos=sample;
        if (changed) {
            recording++;
            advanceMs = 0;
            mediaLines = LrcTimeline.EMPTY;
            vocals = List.of();
            vocalIndex = 0;
            alignment = null;
            plainLines = List.of();
            if (!hasImport()) plainIndex = 0;
            lyricProvider = "";
            VisionLyricsLookup.trackChanged();
        }
    }
    public static void setMediaLyrics(String artist, String title, String lrc) {
        setMediaLyrics(artist,title,new LyricsResult(lrc,"","LRC"));
    }
    public static void setMediaLyrics(String artist,String title,LyricsResult lyrics){
        if(artist.equals(mediaArtist)&&title.equals(mediaTitle)){
            vocals = lyrics.vocals();
            automaticPlain = vocals.isEmpty() && lyrics.timed().isBlank() && lyrics.hasText();
            if (vocals.isEmpty() && lyrics.hasText()) {
                vocals = List.of(new LyricsResult.Vocal(trackLabel(), lyrics));
            }
            vocalIndex = 0;
            alignment = null;
            mediaLines=LrcTimeline.parse(lyrics.timed());plainLines=lyrics.plainLines();lyricProvider=lyrics.source();
            if (!hasImport()) plainIndex = 0;
        }
    }
    static List<LyricsResult.Vocal> vocals() { return vocals; }
    static int vocalIndex() { return vocalIndex; }

    static int activeRow(List<LrcTimeline.Line> rows) {
        if (hasImport()) return 0;
        if (plainMode()) return plainIndex;
        long time = lyricPosition();
        for (int i=rows.size()-1; i>=0; i--) if (rows.get(i).millis() <= time) return i;
        return 0;
    }

    /** Keep the timing of earlier sections when adding a new mark. No timestamps are inferred for plain words. */
    static boolean refineTempo(int index, int line) {
        if (!mediaConnected() || !mediaPositionKnown || !anchored(index) || hasImport() || manualClock) return false;
        var rows = mediaLines.vocalLines();
        if (line < 0 || line >= rows.size()) return false;
        double tempo=alignment.append(livePosition(),rows.get(line).millis());
        if(tempo==0)return false;
        advanceMs = 0;
        lyricProvider = "Темп " + Math.round(tempo*1000)/10.0 + "% · " + vocals.get(index).label();
        return true;
    }

    /** Bind the selected original cue to the player position at the moment the user clicks. */
    static boolean chooseVocal(int index, int line, boolean align) {
        if (!mediaConnected() || index < 0 || index >= vocals.size()) return false;
        var vocal = vocals.get(index);
        var cues = LrcTimeline.parse(vocal.song().timed());
        var rows = cues.vocalLines();
        var words = rows.isEmpty() ? vocal.song().plainLines() : rows.stream().map(LrcTimeline.Line::text).toList();
        if (line < 0 || line >= words.size() || (align && (!mediaPositionKnown || rows.isEmpty()))) return false;
        clearImport();
        advanceMs = 0;
        automaticPlain = false;
        vocalIndex = index;
        plainLines = words;
        plainIndex = line;
        mediaLines = align ? cues : LrcTimeline.EMPTY;
        alignment = align ? new Alignment(livePosition(), rows.get(line).millis()) : null;
        lyricProvider = (align ? "По строке · " : "Вокал · ") + vocal.label();
        VisionLyricsLookup.remember(align ? new VocalChoice(index,alignment) : null);
        return true;
    }

    public static boolean plainMode(){
        return !selectedWords().isEmpty() && (selectedTimeline().isEmpty() || playbackPosition() < 0);
    }
    public static int plainLineCount(){return selectedWords().size();}
    public static int plainLineIndex(){return plainIndex;}
    public static void movePlainLine(int direction){if(plainLineCount()>0)plainIndex=Math.floorMod(plainIndex+direction,plainLineCount());}
    public static void clearMediaTrack() {
        advanceMs = 0;
        mediaArtist = mediaTitle = mediaProvider = mediaUrl = "";
        soundCloud = browser = false;
        vocals = List.of();vocalIndex = 0;alignment = null;
        mediaLines = LrcTimeline.EMPTY;plainLines=List.of();lyricProvider="";mediaReceivedNanos = 0;
        if (!hasImport()) { plainIndex = 0; useAutomaticClock(); }
        VisionLyricsLookup.trackChanged();
    }
    private static long livePosition() {
        long position=clock.position(mediaPaused?mediaReceivedNanos:System.nanoTime());
        return mediaDurationMs>0?Math.min(position,mediaDurationMs):position;
    }
    public static void poll() {
        long now = System.nanoTime();
        if (now - lastPollNanos < 1_000_000_000L) return;
        lastPollNanos = now;
        try {
            long stamp = Files.isRegularFile(FILE) ? Files.getLastModifiedTime(FILE).toMillis() : -1;
            if (stamp == loadedStamp) return;
            loadedStamp = stamp; timeline = LrcTimeline.EMPTY;
            if (stamp < 0 || Files.size(FILE) > 128 * 1024) return;
            timeline = LrcTimeline.parse(Files.readString(FILE, StandardCharsets.UTF_8));
            startedAt = now;
        } catch (IOException e) { timeline = LrcTimeline.EMPTY; }
    }
    public static boolean importText(String text) {
        if (text == null || text.isBlank() || text.length() > 200_000) return false;
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        LrcTimeline parsed = LrcTimeline.parse(text);
        if (!parsed.isEmpty() && !parsed.hasWords()) return false;
        List<String> words = new LyricsResult("", parsed.isEmpty() ? text : parsed.words(), "").plainLines();
        if (words.isEmpty()) return false;
        importedTimeline = parsed;
        importedWords = words;
        plainIndex = 0;
        if (!mediaConnected()) lastTrack = null;
        useAutomaticClock();
        return true;
    }
    public static boolean hasImport() { return !importedWords.isEmpty(); }
    public static void clearImport() {
        importedTimeline = LrcTimeline.EMPTY;
        importedWords = List.of();
        plainIndex = 0;
        useAutomaticClock();
    }
    private static LrcTimeline selectedTimeline() {
        if (hasImport()) return importedTimeline;
        // A plain online fallback may be browsed without replacing a user's local timed LRC.
        return mediaConnected() && !automaticPlain && (!mediaLines.isEmpty() || !vocals.isEmpty()) ? mediaLines : timeline;
    }
    private static List<String> selectedWords() {
        return hasImport() ? importedWords : mediaConnected() ? plainLines : List.of();
    }
    public static boolean hasTimedLyrics() {
        poll();
        return selectedTimeline().hasWords();
    }
    public static boolean manualClock() { return manualClock; }
    public static boolean manualPlaying() { return manualClock && manualPlaying; }
    public static void useAutomaticClock() { manualClock = false; manualPlaying = false; }
    public static boolean setManualClock(long positionMs, boolean playing) {
        if (positionMs < 0 || positionMs > 60_000_000 || !hasTimedLyrics()) return false;
        manualClock = true;
        manualPlaying = playing;
        manualPositionMs = positionMs;
        manualStartedAt = System.nanoTime();
        return true;
    }
    /** -1 means the active source has no trustworthy playback position. */
    public static long playbackPosition() {
        if (manualClock) {
            return manualPositionMs + (manualPlaying ? (System.nanoTime() - manualStartedAt) / 1_000_000L : 0);
        }
        if (mediaConnected()) return mediaPositionKnown ? livePosition() : -1;
        if (hasImport() || timeline.isEmpty()) return -1;
        return Math.max(0, (System.nanoTime() - startedAt) / 1_000_000L);
    }
    private static long lyricPosition() {return lyricPosition(playbackPosition());}
    private static long lyricPosition(long position) {
        if (position < 0) return -1;
        position += advanceMs;
        return alignment != null && mediaConnected() && !manualClock && !hasImport()
            ? alignment.at(position) : position;
    }
    public record Caption(String text,Object source,long recording,long cue) {}
    public static Caption caption() {
        poll();
        long playback=playbackPosition();
        LrcTimeline selected=selectedTimeline();
        var words=selectedWords();
        if (!words.isEmpty() && (selected.isEmpty() || playback<0)) {
            return new Caption(words.get(plainIndex),words,recording,plainIndex);
        }
        long position=lyricPosition(playback);
        String line = selected.at(position);
        if (line == null && (hasImport() || mediaConnected() || !selected.isEmpty())) line = "";
        if(!manualClock && !hasImport() && mediaConnected() && mediaDurationMs>0 && playback>=mediaDurationMs)
            return new Caption("",selected,recording,-1);
        return new Caption(line,selected,recording,selected.cue(position));
    }
    public static String current() { return caption().text(); }
    public static float progress() {
        long position = lyricPosition();
        return position < 0 ? -1 : selectedTimeline().progress(position);
    }
    public static String testLine(String... rows) { return LrcTimeline.parse(String.join("\n", rows)).at(1500); }
}
