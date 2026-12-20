package com.visionmod;

import java.net.URI;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Decodes MPRIS metadata produced by the system gdbus tool, not a shell command. */
public record SystemMediaTrack(String provider,String title,String artist,long positionMs,boolean paused,
                               long durationMs,double playbackRate,boolean positionKnown,String sourceUrl,boolean soundCloudHint) {
    public SystemMediaTrack(String provider,String title,String artist,long positionMs,boolean paused,
                            long durationMs,double playbackRate,boolean positionKnown,String sourceUrl){
        this(provider,title,artist,positionMs,paused,durationMs,playbackRate,positionKnown,sourceUrl,false);
    }
    public SystemMediaTrack(String provider,String title,String artist,long positionMs,boolean paused){
        this(provider,title,artist,positionMs,paused,0,1,true,"");
    }
    public SystemMediaTrack(String provider,String title,String artist,long positionMs,boolean paused,long durationMs,double playbackRate,boolean positionKnown){
        this(provider,title,artist,positionMs,paused,durationMs,playbackRate,positionKnown,"");
    }
    public SystemMediaTrack {
        provider=clean(provider,140);title=clean(title,140);artist=clean(artist,140);sourceUrl=clean(sourceUrl,2048);
        positionMs=Math.clamp(positionMs,0,86_400_000L);
        durationMs=Math.clamp(durationMs,0,86_400_000L);
        playbackRate=Double.isFinite(playbackRate)&&playbackRate>0?Math.clamp(playbackRate,.25,4):1;
    }
    private static final Pattern BROWSER = Pattern.compile(
        "(?i)(?:^|[^a-z0-9])(?:googlechrome|chrome|chromium|firefox|msedge|microsoftedge|edge|brave|vivaldi|opera|operagx|yandexbrowser|browser|librewolf|waterfox|zen-browser|thorium)(?:$|[^a-z0-9])");
    private static final Pattern SERVICE = Pattern.compile("(?i)(?:(?:www|m)\\.)?soundcloud(?:\\.com)?/?");
    private static final Pattern TRACK_PATH = Pattern.compile(
        "(/[-a-zA-Z0-9_]+/[-a-zA-Z0-9_]+)(?:/in/[-a-zA-Z0-9_]+/sets/[-a-zA-Z0-9_]+)?/?");
    private static final Pattern NON_TRACK = Pattern.compile(
        "(?i)/(?:discover|you|search|settings|upload|stream|stations|charts|pages|messages|notifications)/.*|/.+/(?:tracks|popular-tracks|albums|sets|reposts|likes|followers|following)");

    private static URI soundCloudUrl(String value) {
        if(value==null || !value.regionMatches(true,0,"http",0,4))return null;
        try {
            URI uri=URI.create(value);
            String host=uri.getHost();
            if(uri.getScheme()==null || !uri.getScheme().matches("(?i)https?") || uri.getRawUserInfo()!=null ||
               host==null || !host.matches("(?i)(?:www\\.|m\\.|on\\.)?soundcloud\\.com")) return null;
            return uri;
        }catch(IllegalArgumentException ignored){return null;}
    }
    /** Stable public track path, without playlist context, playback time or tracking parameters. */
    public String soundCloudPath() { return soundCloudPath(sourceUrl); }
    static String soundCloudPath(String sourceUrl) {
        URI url=soundCloudUrl(sourceUrl);
        if(url==null || url.getPort()!=-1 || "on.soundcloud.com".equalsIgnoreCase(url.getHost())) return "";
        String query=url.getQuery();
        if(query!=null && query.toLowerCase(Locale.ROOT).replace("_","").contains("secrettoken"))return "";
        Matcher m=TRACK_PATH.matcher(url.getRawPath());
        return m.matches() && !NON_TRACK.matcher(m.group(1)).matches() ? m.group(1) : "";
    }
    public boolean isSoundCloud(){
        return soundCloudHint || provider.toLowerCase(Locale.ROOT).contains("soundcloud") || soundCloudUrl(sourceUrl)!=null
            || title.matches("(?iu).*[|·—–-]\\s*(?:Listen online for free on )?SoundCloud$");
    }
    /** Browser's session has no page URL and no known service. Never infer the website from an uploader name. */
    public boolean isBrowser(){
        return sourceUrl.isBlank() && BROWSER.matcher(provider).find() && !isSoundCloud() && !isYandex()
            && !title.matches("(?iu).*[|·—–-]\\s*(?:YouTube(?: Music)?|Spotify)$");
    }
    // WinRT gives browser application IDs instead of the website. Only use explicit
    // service metadata locally; do not copy the subtitle/album to artist or title.
    static boolean soundCloudLabel(String text) {
        return SERVICE.matcher(text.strip()).matches() || soundCloudUrl(text.strip())!=null;
    }
    static String publicTrackUrl(String url,String... metadata) {
        if(!url.isBlank())return url;
        for(String field:metadata){
            String path=soundCloudPath(field.strip());
            if(!path.isEmpty())return "https://soundcloud.com"+path;
        }
        return "";
    }
    static String credit(String artist,String albumArtist) {
        if(!artist.isBlank() && !soundCloudLabel(artist))return artist;
        return soundCloudLabel(albumArtist)?"":albumArtist;
    }
    public boolean isYandex(){
        String app=provider.toLowerCase(java.util.Locale.ROOT);
        return app.matches(".*яндекс[ ._-]*музыка.*")||app.matches("(?s).*(?:yandex[.a-z0-9_-]*music|music[.a-z0-9_-]*yandex).*")||
            sourceUrl.toLowerCase(java.util.Locale.ROOT).matches("https?://music\\.yandex\\.[a-z.]+/.*")||
            title.toLowerCase(java.util.Locale.ROOT).matches("(?s).*(?:яндекс[ .]?музык[ае]|yandex music)\\s*$");
    }
    public String serviceName(){return isYandex()?"Яндекс Музыка":isSoundCloud()?"SoundCloud":provider.toLowerCase(java.util.Locale.ROOT).contains("spotify")?"Spotify":"Системный плеер";}
    public int selectionScore(){return (paused?0:4)+(positionKnown?2:0)+((isYandex()||isSoundCloud())?1:0);}
    private static String clean(String value,int maxCodePoints){
        if(value==null)return "";
        value=value.replaceAll("[\\p{Cntrl}§]"," ").strip();
        int length=Math.min(maxCodePoints,value.codePointCount(0,value.length()));
        return value.substring(0,value.offsetByCodePoints(0,length));
    }
    // Match runs of ordinary characters at once. A long native metadata field
    // must not put a regex stack frame on the stack for every character.
    private static final String QUOTED="(?:'((?:\\\\.|[^'\\\\]++)*+)'|\"((?:\\\\.|[^\"\\\\]++)*+)\")";
    public static SystemMediaTrack fromMpris(String source,String data) {
        String album=property(data,"xesam:album");
        String url=publicTrackUrl(property(data,"xesam:url"),album);
        String title=property(data,"xesam:title");
        if(title.isBlank())title=localFileTitle(url);
        if(title.isBlank()){
            // A public permalink can be the only track identifier. The slug is
            // merely a search seed, never a guess about the singer from the uploader.
            String path=soundCloudPath(url);
            String slug=path.substring(path.lastIndexOf('/')+1);
            if(!slug.matches("(?i)(?:track-)?[0-9_-]*"))title=slug.replace('-', ' ').replace('_', ' ');
        }
        String primary=credits(data,"xesam:artist"),albumArtist=credits(data,"xesam:albumArtist");
        String artist=credit(primary,albumArtist);
        boolean sc=url.isBlank() && (soundCloudLabel(album) || soundCloudLabel(primary) || soundCloudLabel(albumArtist));
        String status=property(data,"PlaybackStatus");
        if(status.equals("Stopped"))title="";
        Matcher pos=Pattern.compile("['\"]Position['\"]\\s*:\\s*<(?:int64\\s+|uint64\\s+)?(\\d+)>").matcher(data);
        long millis=0;boolean known=pos.find();
        if(known)try{millis=Long.parseLong(pos.group(1))/1000;}catch(NumberFormatException ignored){known=false;}
        long duration=(long)(number(data,"mpris:length",0)/1000);
        return new SystemMediaTrack(source,title,artist,millis,!status.equals("Playing"),duration,number(data,"Rate",1),known,url,sc);
    }
    static long positionFromMprisProperty(String data){
        Matcher position=Pattern.compile("^\\s*\\(<(?:int64\\s+|uint64\\s+)?(\\d+)>,\\)\\s*$").matcher(data);
        if(position.matches())try{return Long.parseLong(position.group(1))/1000;}catch(NumberFormatException ignored){}
        return -1;
    }
    SystemMediaTrack atPosition(long millis){
        return new SystemMediaTrack(provider,title,artist,millis,paused,durationMs,playbackRate,true,sourceUrl,soundCloudHint);
    }
    private static String localFileTitle(String url){
        try{
            URI uri=URI.create(url);
            if(!"file".equalsIgnoreCase(uri.getScheme())||uri.getPath()==null)return "";
            String path=uri.getPath(),name=path.substring(path.lastIndexOf('/')+1);
            int dot=name.lastIndexOf('.');
            if(dot>0&&name.substring(dot+1).toLowerCase(Locale.ROOT).matches("mp3|flac|m4a|mp4|aac|alac|ogg|opus|wav|wma|aiff|webm"))
                return name.substring(0,dot);
        }catch(IllegalArgumentException ignored){}
        return "";
    }
    private static double number(String data,String key,double fallback){
        Matcher m=Pattern.compile("['\"]"+Pattern.quote(key)+"['\"]\\s*:\\s*<(?:int64\\s+|uint64\\s+|double\\s+)?(-?\\d+(?:\\.\\d+)?)>").matcher(data);
        if(m.find())try{return Double.parseDouble(m.group(1));}catch(NumberFormatException ignored){}
        return fallback;
    }
    private static String property(String data,String key) {
        Matcher m=Pattern.compile("['\"]"+Pattern.quote(key)+"['\"]\\s*:\\s*<\\s*"+QUOTED).matcher(data);
        return m.find()?unescape(m.group(1)!=null?m.group(1):m.group(2)):"";
    }
    private static final Pattern CREDIT=Pattern.compile("\\s*"+QUOTED+"\\s*([,\\]])");
    private static String credits(String data,String key) {
        Matcher list=Pattern.compile("['\"]"+Pattern.quote(key)+"['\"]\\s*:\\s*<\\s*(?:@as\\s*)?\\[").matcher(data);
        // Some players publish a string where the MPRIS spec calls for a string array.
        if(!list.find())return property(data,key);
        var names=new LinkedHashSet<String>();
        Matcher m=CREDIT.matcher(data);
        int start=list.end();
        while(m.region(start,data.length()).lookingAt() && names.size()<12) {
            String name=unescape(m.group(1)!=null?m.group(1):m.group(2)).strip();
            if(!name.isEmpty())names.add(name);
            if(m.group(3).equals("]"))break;
            start=m.end();
        }
        return String.join(", ",names);
    }
    private static String unescape(String input) {
        StringBuilder text=new StringBuilder();
        for(int i=0;i<input.length();i++){
            char c=input.charAt(i);
            if(c=='\\'&&i+1<input.length()){
                c=input.charAt(++i);
                if(c=='n'||c=='r'||c=='t')c=' ';
            }
            if(!Character.isISOControl(c)&&c!='§')text.append(c);
        }
        return text.toString();
    }
}
