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
    private static long mediaPositionMs, mediaReceivedNanos;
    private static long lastRawPosition, changedPositionAt;
    private static long recording;
    private static long mediaDurationMs;
    private static double mediaRate=1;
    private static boolean mediaPaused,mediaPositionKnown=true;
    private static java.util.List<String> plainLines=java.util.List.of();
    private static int plainIndex;
    private static List<LyricsResult.Vocal> vocals = List.of();
    private static int vocalIndex;
    private record Alignment(long player, long cue, double tempo) {
        long at(long position) { return cue + Math.round((position - player) * tempo); }
    }
    private static Alignment alignment;
    private static boolean repeatedSample;
    static boolean anchored(int index) { return alignment != null && vocalIndex == index; }
    private static int advanceMs;
    public static int advanceMs() { return advanceMs; }
    public static void setAdvanceMs(int value) { advanceMs = Math.clamp(value, -5000, 5000); }
    private static String lyricProvider="";
    private static String mediaUrl="";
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
    static boolean soundCloudTrack() { return trackLocation().startsWith("soundcloud:/"); }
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
        mediaArtist=track.artist();mediaTitle=track.title();mediaProvider=track.provider();mediaUrl=track.sourceUrl();
        long sample=Math.min(observedNanos,System.nanoTime());
        long position=track.positionMs();
        // A browser can repeat a coarsely sampled position regardless of the service.
        // Do not assume a Windows browser will identify SoundCloud or Yandex by name.
        // Never restart the interpolated clock on every poll. Pauses and seeks snap.
        repeatedSample = false;
        if(!changed && !mediaPaused && !track.paused() &&
            track.positionKnown() && mediaPositionKnown && sample>=mediaReceivedNanos) {
            long predicted=mediaPositionMs+(long)((sample-mediaReceivedNanos)/1_000_000.0*mediaRate);
            if(position==lastRawPosition){
                repeatedSample = true;
                position=predicted;
            } else if(position>lastRawPosition && Math.abs(position-predicted)<300 &&
                    sample-changedPositionAt<1_500_000_000L) {
                position=predicted+Math.round((position-predicted)*.24);
            }
        }
        if(changed || lastRawPosition!=track.positionMs()) changedPositionAt=sample;
        lastRawPosition=track.positionMs();
        mediaPositionMs=position;mediaPaused=track.paused();
        // Ignore missing samples and rounding jitter, but revalidate a provisional lookup
        // as soon as the player identifies the length of this recording.
        boolean refined = !changed && track.durationMs() > 0 &&
            (mediaDurationMs == 0 || Math.abs(mediaDurationMs - track.durationMs()) >= 1000);
        if (changed || refined) mediaDurationMs = track.durationMs();
        if (refined) VisionLyricsLookup.durationChanged();
        mediaRate=track.playbackRate();mediaPositionKnown=track.positionKnown();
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
            if (vocals.isEmpty() && !lyrics.timed().isBlank()) {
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

    /** Measure a tempo against the same first anchor. No timestamps are inferred for plain words. */
    static boolean refineTempo(int index, int line) {
        if (!mediaConnected() || !mediaPositionKnown || !anchored(index) || hasImport() || manualClock) return false;
        var rows = mediaLines.vocalLines();
        if (line < 0 || line >= rows.size()) return false;
        long elapsed = livePosition() - alignment.player();
        if (elapsed < 8000) return false;
        double tempo = (rows.get(line).millis() - alignment.cue()) / (double)elapsed;
        if (tempo < 0.5 || tempo > 2) return false;
        alignment = new Alignment(alignment.player(), alignment.cue(), tempo);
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
        vocalIndex = index;
        plainLines = words;
        plainIndex = line;
        mediaLines = align ? cues : LrcTimeline.EMPTY;
        alignment = align ? new Alignment(livePosition(), rows.get(line).millis(), 1) : null;
        lyricProvider = (align ? "По строке · " : "Вокал · ") + vocal.label();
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
        vocals = List.of();vocalIndex = 0;alignment = null;
        mediaLines = LrcTimeline.EMPTY;plainLines=List.of();lyricProvider="";mediaReceivedNanos = 0;
        if (!hasImport()) { plainIndex = 0; useAutomaticClock(); }
        VisionLyricsLookup.trackChanged();
    }
    private static long livePosition() {
        long position=mediaPositionMs+(mediaPaused?0:(long)(Math.max(0,(System.nanoTime()-mediaReceivedNanos)/1_000_000.0)*mediaRate));
        // Bound a frozen native estimate once, including interpolation between repeated polls.
        if (repeatedSample) position = Math.min(position, lastRawPosition + Math.round(1250*mediaRate));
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
        return mediaConnected() && (!mediaLines.isEmpty() || !vocals.isEmpty()) ? mediaLines : timeline;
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
    private static long lyricPosition() {
        long position = playbackPosition();
        if (position < 0) return -1;
        position += advanceMs;
        return alignment != null && mediaConnected() && !manualClock && !hasImport()
            ? alignment.at(position) : position;
    }
    public record Caption(String text,String upcoming,Object source,long recording,long cue,long next) {
        public Caption(String text,String upcoming){this(text,upcoming,null,0,0,-1);}
    }
    public static Caption caption() {
        poll();
        if (plainMode()) {
            var words=selectedWords();
            int next=plainIndex+1;
            return new Caption(words.get(plainIndex),next<words.size()?words.get(next):"",words,recording,plainIndex,next);
        }
        long position = lyricPosition();
        LrcTimeline selected = selectedTimeline();
        String line = selected.at(position);
        if (line == null && (hasImport() || mediaConnected() || !selected.isEmpty())) line = "";
        if(!manualClock && !hasImport() && mediaConnected() && mediaDurationMs>0 && playbackPosition()>=mediaDurationMs)
            return new Caption("","",selected,recording,-1,-1);
        return new Caption(line,selected.upcoming(position),selected,recording,selected.cue(position),selected.nextCue(position));
    }
    public static String current() { return caption().text(); }
    public static float progress() {
        long position = lyricPosition();
        return position < 0 ? -1 : selectedTimeline().progress(position);
    }
    public static String testLine(String... rows) { return LrcTimeline.parse(String.join("\n", rows)).at(1500); }
}
