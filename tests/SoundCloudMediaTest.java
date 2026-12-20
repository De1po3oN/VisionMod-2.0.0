package com.visionmod;

import com.google.gson.JsonObject;

/** Native media samples only. No account, HTTP requests or recordings. */
public final class SoundCloudMediaTest {
    private static int checked;
    private static void check(boolean ok,String message) {
        checked++;
        if(!ok)throw new AssertionError(message);
    }

    private static void windows() throws Exception {
        JsonObject doc=new JsonObject();
        doc.addProperty("provider","Chrome");
        doc.addProperty("title","Голодный волк");
        doc.addProperty("artist","uploader");
        doc.addProperty("positionMs",5700);
        doc.addProperty("durationMs",201000);
        doc.addProperty("rate",1);
        doc.addProperty("paused",false);
        doc.addProperty("positionKnown",true);
        doc.addProperty("stampMs",112);
        doc.addProperty("ageMs",300);
        try(var reader=new SystemMediaReader()){
            var unknown=reader.decodeWindows(doc.toString());
            check(unknown.isBrowser() && !unknown.isSoundCloud(),"Chrome with no service is a browser");
            doc.addProperty("album","SoundCloud");
            var sc=reader.decodeWindows(doc.toString());
            check(sc.isSoundCloud() && !sc.isBrowser() && sc.serviceName().equals("SoundCloud"),"Album label identifies the browser service");
            check(sc.artist().equals("uploader") && sc.title().equals("Голодный волк"),"Keep native title and artist intact");
            check(sc.positionMs()==6000 && sc.durationMs()==201000,"Hint survives WinRT age compensation");
            doc.remove("album");
            doc.addProperty("subtitle","soundcloud.com");
            var sub=reader.decodeWindows(doc.toString());
            check(sub.isSoundCloud() && sub.sourceUrl().isEmpty(),"Site subtitle does not invent a URL");
            doc.addProperty("subtitle","https://m.soundcloud.com/artist/track?si=private#t=15");
            var url=reader.decodeWindows(doc.toString());
            check(url.isSoundCloud() && url.sourceUrl().equals("https://soundcloud.com/artist/track"),"Retain only a genuine public permalink from the subtitle");
            doc.remove("subtitle");
            doc.addProperty("artist","SoundCloud");
            doc.addProperty("albumArtist","Исполнитель");
            var fallback=reader.decodeWindows(doc.toString());
            check(fallback.artist().equals("Исполнитель") && fallback.isSoundCloud(),"Use album artist instead of service placeholder");
            doc.addProperty("artist","MySoundCloudFan");
            doc.addProperty("album","SoundCloud-like compilation");
            doc.addProperty("subtitle","unrelated browser data");
            var unrelated=reader.decodeWindows(doc.toString());
            check(unrelated.isBrowser() && !unrelated.isSoundCloud() && unrelated.sourceUrl().isBlank(),"No service inferred from partial names or unrelated text");

            doc.addProperty("positionKnown",false);
            doc.addProperty("stampMs",0);
            doc.addProperty("ageMs",0);
            check(!reader.decodeWindows(doc.toString()).positionKnown(),"Single uncertain position doesn't supply a clock");
            doc.addProperty("positionMs",5850);
            var moving=reader.decodeWindows(doc.toString());
            check(moving.positionKnown() && moving.positionMs()==5850,"Real changing position can work without a valid WinRT stamp");
            doc.addProperty("title","Следующая песня");
            check(!reader.decodeWindows(doc.toString()).positionKnown(),"A new title must establish its own clock");
            doc.addProperty("positionMs",0);
            check(!reader.decodeWindows(doc.toString()).positionKnown(),"No false position on an empty sample");
        }
    }

    private static SystemMediaTrack linux(String info) {
        return SystemMediaTrack.fromMpris("org.mpris.MediaPlayer2.chromium.instance220",
            "({'PlaybackStatus': <'Playing'>, 'Metadata': <{"+info+"}>},)");
    }

    private static void linux() {
        var duet=linux("'xesam:title': <'Wolf'>, 'xesam:artist': <['', 'Аня', \"O’Neil\", 'Аня']>, 'xesam:album': <'SoundCloud'>");
        check(duet.artist().equals("Аня, O’Neil") && duet.isSoundCloud(),"Preserve multiple non-empty MPRIS artists");
        check(!duet.positionKnown() && duet.atPosition(2000).isSoundCloud(),"Hint survives a separate Position query");
        var scalar=linux("'xesam:title': <'Волк'>, 'xesam:artist': <'Группа'>");
        check(scalar.isBrowser() && scalar.artist().equals("Группа"),"Tolerate scalar MPRIS artist values");
        var album=linux("'xesam:title': <'Track'>, 'xesam:artist': <@as []>, 'xesam:albumArtist': <['One', 'Two']>");
        check(album.artist().equals("One, Two"),"Empty artist list uses album credits");
        var playlist=linux("'xesam:url': <'https://soundcloud.com/user/golodnyy-volk/in/artist/sets/pvp?si=abc'>");
        check(playlist.soundCloudPath().equals("/user/golodnyy-volk"),"Discard playlist context");
        check(playlist.title().equals("golodnyy volk") && playlist.artist().isBlank(),"Missing title can seed public track lookup without treating uploader as artist");
        var shortLink=linux("'xesam:title': <'Title'>, 'xesam:url': <'https://on.soundcloud.com/abc'>");
        check(shortLink.isSoundCloud() && shortLink.soundCloudPath().isEmpty(),"Share links identify only the site");
        var homepage=linux("'xesam:title': <'Title'>, 'xesam:url': <'https://soundcloud.com/'>");
        check(homepage.isSoundCloud() && homepage.soundCloudPath().isEmpty(),"Root URL identifies the site");
        for(String url:new String[]{
            "https://soundcloud.com/you/likes","https://soundcloud.com/search/sounds","https://soundcloud.com/artist/sets",
            "https://soundcloud.com/artist/secret/s-abc","https://soundcloud.com/artist/secret?secret_token=abc",
            "https://soundcloud.com/artist/secret?secret%5ftoken=abc","https://soundcloud.com/artist/%2Fsecret",
            "https://soundcloud.com@unrelated.example/user/track","https://soundcloud.com.example/user/track",
            "https://third.party/user/track","file:///tmp/other.dat"
        }) {
            var item=linux("'xesam:url': <'"+url+"'>");
            check(item.title().isBlank() && item.soundCloudPath().isBlank(),"No synthetic name or path from unrelated/private metadata");
        }
    }

    public static void main(String[] args)throws Exception {
        windows();
        linux();
        for(String app:new String[]{"Chrome","MSEdge","Firefox","org.mpris.MediaPlayer2.firefox.instance23","com.brave.Browser"})
            check(new SystemMediaTrack(app,"Song","DJ",1000,false).isBrowser(),"Generic browser "+app);
        for(String app:new String[]{"Spotify","YandexMusic","SoundCloud","SomeOtherChromePlayer"})
            check(!new SystemMediaTrack(app,"Song","DJ",1000,false).isBrowser(),"Non-browser app "+app);
        check(!new SystemMediaTrack("Chrome","Song | Яндекс Музыка","DJ",1000,false).isBrowser(),"Yandex page");
        check(!new SystemMediaTrack("Firefox","Song | SoundCloud","DJ",1000,false).isBrowser(),"SoundCloud page");
        System.out.println("PASS: "+checked+" SoundCloud and browser session checks (MPRIS and WinRT samples)");
    }
}
