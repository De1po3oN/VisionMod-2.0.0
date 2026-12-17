package com.visionmod;

/** Actual words and their provenance. Plain words never acquire invented timestamps. */
public record LyricsResult(String timed, String plain, String source, long durationMs, java.util.List<Vocal> vocals) {
    /** An original is not a timeline for the whole mix. Keep its cues available for manual alignment. */
    public record Vocal(String label, LyricsResult song, long recordingMs) {
        public Vocal(String label, LyricsResult song) { this(label,song,song.durationMs()); }
    }
    public LyricsResult(String timed, String plain, String source) { this(timed, plain, source, 0); }
    public LyricsResult(String timed, String plain, String source, long durationMs) {
        this(timed, plain, source, durationMs, java.util.List.of());
    }
    public LyricsResult withDuration(long ms) {
        return hasText() && ms > 0 ? new LyricsResult(timed, plain, source, ms, vocals) : this;
    }
    public static final LyricsResult EMPTY=new LyricsResult("","","");
    public LyricsResult {
        vocals = java.util.List.copyOf(vocals);
        timed=timed==null?"":timed;plain=plain==null?"":plain;source=source==null?"":source;
        LrcTimeline timeline=LrcTimeline.parse(timed);
        if(!timeline.hasWords())timed="";
        if(plain.length()>200_000)plain="";
        if(plain.isBlank()&&!timed.isBlank())plain=timeline.words();
        // Keep the words even if a catalog attached the full song's clock to a cut.
        // A trailing blank timestamp (silence) is not a lyric cue.
        if (durationMs>0 && timeline.lastWordMs()>durationMs+2000) timed="";
        plain=plain.replaceAll("[\\p{Cntrl}&&[^\\r\\n\\t]]|§","").strip();
    }
    // An ambiguous search has previews but no selected lyrics to show in the world.
    boolean needsChoice() { return !vocals.isEmpty() && !hasText(); }
    /** A title-only lookup is unrestricted by length, so remixes stay selectable.
     * Use the playing length to order previews, never as a reason to start a clock. */
    LyricsResult rankChoices(long playingMs) {
        if (!needsChoice() || playingMs<=0) return this;
        var sorted=vocals.stream().sorted(java.util.Comparator.comparingLong(v -> {
            long length=v.recordingMs();
            return length<=0 ? Long.MAX_VALUE : Math.abs(length-playingMs);
        })).toList();
        return new LyricsResult(timed,plain,source,durationMs,sorted);
    }
    public boolean hasText(){return !timed.isBlank()||!plain.isBlank();}
    public java.util.List<String> plainLines(){
        var lines=new java.util.ArrayList<String>();
        for(String row:plain.split("\\R")){
            row=row.strip();
            while(!row.isBlank()&&lines.size()<1200){
                int end=row.offsetByCodePoints(0,Math.min(50,row.codePointCount(0,row.length())));
                if(end<row.length()){int space=row.lastIndexOf(' ',end);if(space>20)end=space;}
                lines.add(row.substring(0,end).strip());row=row.substring(end).strip();
            }
            if(lines.size()==1200)break;
        }
        return java.util.List.copyOf(lines);
    }
}
