package com.visionmod;

import net.fabricmc.loader.api.FabricLoader;

import java.awt.Desktop;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Optional modules and integrations. Never download or execute third-party code automatically. */
public final class VisionAdvanced {
    private static final Path CONFIG = FabricLoader.getInstance().getConfigDir().resolve("visionmod/advanced.properties");
    public static boolean smallTotemAnimation = false;
    /** 50, 75 or 100 percent. */
    public static int totemAnimationPercent = 75;
    public static boolean noMovement;
    public static boolean pearlClutch;
    public static boolean crystalOptimizer;
    public static boolean cameraBlur=true;
    public static int blurStrength=1;
    public static boolean crosshairOutline=true;
    public static boolean waypoints=false;
    public static int lyricSize=100;
    public static int lyricColor=LyricStyle.DEFAULT_TEXT;
    static LyricStyle.Face lyricFont=LyricStyle.Face.INTER;
    static LyricStyle.Edge lyricOutline=LyricStyle.Edge.SHADOW;
    static int lyricOutlineColor=LyricStyle.DEFAULT_EDGE;
    static final int DEFAULT_HITBOX_COLOR=0xFFFFFFFF;
    public static int hitboxColor=DEFAULT_HITBOX_COLOR;
    public static int hitTint=0;
    public static int worldTop=0;
    public static int worldBottom=0;
    public enum RocketMode {
        ELYTRA("С элитрами"), WITHOUT("Без элитр"), BOTH("Оба режима");
        final String label;
        RocketMode(String label) { this.label=label; }
        boolean shows(boolean equipped) { return this==BOTH || equipped==(this==ELYTRA); }
    }
    public static boolean rocketTimer;
    public static RocketMode rocketMode = RocketMode.ELYTRA;
    public static boolean shulkerGrid = false;

    private VisionAdvanced() { }

    public static void load() {
        if (!Files.isRegularFile(CONFIG)) return;
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(CONFIG)) {
            p.load(in);
            TapeMouse.restore(TapeInterval.read(p));
            CombatModule.read(p);
            for(var filter:VisionFilter.values())filter.load(p);
            smallTotemAnimation = Boolean.parseBoolean(p.getProperty("smallTotemAnimation", "false"));
            noMovement = Boolean.parseBoolean(p.getProperty("noMovement", "false"));
            pearlClutch = Boolean.parseBoolean(p.getProperty("pearlClutch", "false"));
            crystalOptimizer = Boolean.parseBoolean(p.getProperty("crystalOptimizer", "false"));
            cameraBlur=Boolean.parseBoolean(p.getProperty("cameraBlur","true"));
            try { blurStrength=Math.clamp(Integer.parseInt(p.getProperty("blurStrength","1")),0,2); }
            catch(NumberFormatException ignored){blurStrength=1;}
            crosshairOutline=Boolean.parseBoolean(p.getProperty("crosshairOutline","true"));
            waypoints=Boolean.parseBoolean(p.getProperty("waypoints","false"));
            lyricSize=Math.clamp(Integer.parseInt(p.getProperty("lyricSize",Integer.toString(100))),50,200);
            lyricColor=readColor(p,"lyricColor",LyricStyle.DEFAULT_TEXT);
            lyricOutlineColor=readColor(p,"lyricOutlineColor",LyricStyle.DEFAULT_EDGE);
            try {lyricFont=LyricStyle.Face.valueOf(p.getProperty("lyricFont","INTER"));}
            catch(IllegalArgumentException e){lyricFont=LyricStyle.Face.INTER;}
            try {lyricOutline=LyricStyle.Edge.valueOf(p.getProperty("lyricOutline","SHADOW"));}
            catch(IllegalArgumentException e){lyricOutline=LyricStyle.Edge.SHADOW;}
            hitboxColor=readColor(p,"hitboxColor",DEFAULT_HITBOX_COLOR);
            hitTint=Integer.parseInt(p.getProperty("hitTint",Integer.toString(0)));
            worldTop=Integer.parseInt(p.getProperty("worldTop",Integer.toString(0)));
            worldBottom=Integer.parseInt(p.getProperty("worldBottom",Integer.toString(0)));
            rocketTimer = Boolean.parseBoolean(p.getProperty("rocketTimer", "false"));
            try { rocketMode=RocketMode.valueOf(p.getProperty("rocketMode", "ELYTRA")); }
            catch (IllegalArgumentException invalidMode) { rocketMode=RocketMode.ELYTRA; }
            shulkerGrid = Boolean.parseBoolean(p.getProperty("shulkerGrid", "false"));
            int n = Integer.parseInt(p.getProperty("totemAnimationPercent", "75"));
            if (n == 50 || n == 75 || n == 100) totemAnimationPercent = n;
        } catch (Exception ex) { System.err.println("[VisionMod] Advanced config: " + ex); }
    }

    private static int readColor(Properties p,String key,int fallback){
        try{return Integer.parseInt(p.getProperty(key,Integer.toString(fallback)))|0xFF000000;}
        catch(NumberFormatException e){return fallback;}
    }
    public static void save() {
        try {
            Files.createDirectories(CONFIG.getParent());
            Properties p = new Properties();
            TapeMouse.settings().write(p);
            CombatModule.write(p);
            for(var filter:VisionFilter.values())filter.save(p);
            p.setProperty("smallTotemAnimation", Boolean.toString(smallTotemAnimation));
            p.setProperty("noMovement", Boolean.toString(noMovement));
            p.setProperty("pearlClutch", Boolean.toString(pearlClutch));
            p.setProperty("crystalOptimizer", Boolean.toString(crystalOptimizer));
            p.setProperty("cameraBlur",String.valueOf(cameraBlur));
            p.setProperty("blurStrength",String.valueOf(blurStrength));
            p.setProperty("crosshairOutline",String.valueOf(crosshairOutline));
            p.setProperty("waypoints",String.valueOf(waypoints));
            p.setProperty("lyricSize",String.valueOf(lyricSize));
            p.setProperty("lyricColor",String.valueOf(lyricColor));
            p.setProperty("lyricFont",lyricFont.name());
            p.setProperty("lyricOutline",lyricOutline.name());
            p.setProperty("lyricOutlineColor",String.valueOf(lyricOutlineColor));
            p.setProperty("hitboxColor",String.valueOf(hitboxColor));
            p.setProperty("hitTint",String.valueOf(hitTint));
            p.setProperty("worldTop",String.valueOf(worldTop));
            p.setProperty("worldBottom",String.valueOf(worldBottom));
            p.setProperty("rocketTimer", Boolean.toString(rocketTimer));
            p.setProperty("rocketMode",rocketMode.name());
            p.setProperty("shulkerGrid", Boolean.toString(shulkerGrid));
            p.setProperty("totemAnimationPercent", Integer.toString(totemAnimationPercent));
            try (OutputStream out = Files.newOutputStream(CONFIG)) {
                p.store(out, "Vision Mod optional advanced effects");
            }
        } catch (Exception ex) { System.err.println("[VisionMod] Save advanced config: " + ex); }
    }

    public static void cycleTotemSize() {
        totemAnimationPercent = totemAnimationPercent == 100 ? 75 : totemAnimationPercent == 75 ? 50 : 100;
        save();
    }

    public static boolean installed(String modId) {
        return FabricLoader.getInstance().isModLoaded(modId);
    }

    public static boolean openResourcepacksFolder() {
        return openFolder(FabricLoader.getInstance().getGameDir().resolve("resourcepacks"));
    }

    public static boolean openModsFolder() {
        return openFolder(FabricLoader.getInstance().getGameDir().resolve("mods"));
    }

    public static boolean openFolder(Path folder) {
        try {
            Files.createDirectories(folder);
            if (!Desktop.isDesktopSupported()) return false;
            Desktop.getDesktop().open(folder.toFile());
            return true;
        } catch (Exception ex) {
            System.err.println("[VisionMod] Cannot open folder: " + ex);
            return false;
        }
    }

    public static boolean openOfficialPage(String url) {
        try {
            if (!url.startsWith("https://modrinth.com/mod/")) return false;
            if (!Desktop.isDesktopSupported()) return false;
            Desktop.getDesktop().browse(URI.create(url));
            return true;
        } catch (Exception ex) {
            System.err.println("[VisionMod] Cannot open browser: " + ex);
            return false;
        }
    }
}
