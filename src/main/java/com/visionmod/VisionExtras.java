package com.visionmod;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Properties;

/** Independent, low-overhead client enhancements. No server plugin required. */
public final class VisionExtras {
    public static boolean cps = false;
    public static boolean armorHud = false;
    public static boolean hungerHud = false;
    public static boolean crosshair = false;
    public static boolean zoom = true;
    public static boolean fastScroll = false;
    public static boolean targetOutline = false;
    public static boolean snow = false;
    public static boolean hearts = false;
    /** 0 = world-space ambient drift, 1 = view-facing world-space ambient drift. */
    public static int ambientStyle = 0;
    /** 1 = subtle, 2 = balanced, 3 = vivid. Small bounded spawn budget. */
    public static int ambientDensity = 2;
    public static boolean shulkerHud = false;
    public static boolean shulkerTooltip = false;
    public static boolean arrowHitSound = false;
    public static boolean smallSword = false;
    public static boolean smallShield = false;
    public static boolean smallTotem = false;
    public static boolean lowFire = false;
    public static volatile boolean zoomHeld = false;
    public static int crosshairColor = 0xFF48E7F6;
    public static int outlineColor = 0xFFFF78CB;
    public static float zoomFactor = .35f;
    // 16/32/64 cell grids. Runs are cached to avoid thousands of GPU rectangles per frame.
    public static int crosshairGrid = 16;
    public static int crosshairSize = 2;
    private static boolean[] CUSTOM_PIXELS = defaultPixels(16);
    private static int[] runs = buildRuns();

    private static final Path FILE = FabricLoader.getInstance().getConfigDir()
        .resolve("visionmod/extras.properties");
    private static final EquipmentSlot[] ARMOR_SLOTS = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final ItemStack FOOD_ICON=new ItemStack(net.minecraft.world.item.Items.COOKED_BEEF);
    private static final Deque<Long> CLICKS = new ArrayDeque<>();
    private static final Deque<Long> ATTACKS = new ArrayDeque<>(), USES = new ArrayDeque<>();
    private VisionExtras() { }

    private static boolean[] defaultPixels(int grid) {
        boolean[] data = new boolean[grid * grid];
        int center = grid / 2;
        for (int d = 1; d <= 3; d++) {
            data[center * grid + center - d] = true;
            data[center * grid + center + d] = true;
            data[(center - d) * grid + center] = true;
            data[(center + d) * grid + center] = true;
        }
        data[center * grid + center] = true;
        return data;
    }

    public static boolean pixel(int x, int y) {
        return x >= 0 && x < crosshairGrid && y >= 0 && y < crosshairGrid && CUSTOM_PIXELS[y * crosshairGrid + x];
    }
    public static void togglePixel(int x,int y){setPixel(x,y,!pixel(x,y));commitPixels();}
    public static void setPixel(int x,int y,boolean on){
        if(x<0||x>=crosshairGrid||y<0||y>=crosshairGrid)return;
        CUSTOM_PIXELS[y*crosshairGrid+x]=on;
    }
    public static void commitPixels(){runs=buildRuns();save();}
    public static void resetPixels() {
        CUSTOM_PIXELS = defaultPixels(crosshairGrid);
        runs = buildRuns();
        save();
    }
    public static void setCrosshairGrid(int grid) {
        if (grid != 16 && grid != 32 && grid != 64 || grid == crosshairGrid) return;
        boolean[] resized = new boolean[grid * grid];
        // Preserve the drawing's angular size and shape on a larger grid.
        int old = crosshairGrid;
        for (int row = 0; row < old; row++) for (int col = 0; col < old; col++) {
            if (!CUSTOM_PIXELS[row * old + col]) continue;
            int xx = Math.round((col - old / 2f) * grid / old + grid / 2f);
            int yy = Math.round((row - old / 2f) * grid / old + grid / 2f);
            if (xx >= 0 && xx < grid && yy >= 0 && yy < grid) resized[yy * grid + xx] = true;
        }
        crosshairGrid = grid;
        CUSTOM_PIXELS = resized;
        runs = buildRuns();
        save();
    }
    public static void setCrosshairSize(int size) {
        crosshairSize = Math.max(1, Math.min(4, size));
        save();
    }
    public static String pixels() {
        StringBuilder result = new StringBuilder(CUSTOM_PIXELS.length);
        for (boolean value : CUSTOM_PIXELS) result.append(value ? '1' : '0');
        return result.toString();
    }
    public static boolean validPixelString(String encoded) {
        if (encoded == null) return false;
        int length = encoded.length();
        if (length != 81 && length != 256 && length != 1024 && length != 4096) return false;
        for (int i=0; i<length; i++) if (encoded.charAt(i) != '0' && encoded.charAt(i) != '1') return false;
        return true;
    }
    public static void setPixels(String encoded) {
        applyPixels(encoded);
        save();
    }
    private static void applyPixels(String encoded) {
        if (!validPixelString(encoded)) throw new IllegalArgumentException("Invalid crosshair pixel grid");
        int count = encoded.length();
        if (count == 81) { // Old 9x9 user configs remain importable.
            crosshairGrid = 16;
            CUSTOM_PIXELS = new boolean[256];
            for (int y=0; y<9; y++) for (int x=0; x<9; x++)
                CUSTOM_PIXELS[(y+4)*16 + x+4] = encoded.charAt(y*9+x) == '1';
        } else {
            crosshairGrid = (int)Math.sqrt(count);
            CUSTOM_PIXELS = new boolean[count];
            for (int i=0; i<count; i++) CUSTOM_PIXELS[i] = encoded.charAt(i) == '1';
        }
        runs = buildRuns();
    }

    /** Each triplet is x, y, horizontal-run length. Rebuilt only after editing. */
    private static int[] buildRuns() {
        java.util.ArrayList<Integer> list = new java.util.ArrayList<>();
        for (int y=0; y<crosshairGrid; y++) {
            int x = 0;
            while (x < crosshairGrid) {
                if (!CUSTOM_PIXELS[y*crosshairGrid+x]) { x++; continue; }
                int start = x;
                do { x++; } while (x < crosshairGrid && CUSTOM_PIXELS[y*crosshairGrid+x]);
                list.add(start); list.add(y); list.add(x-start);
            }
        }
        int[] result = new int[list.size()];
        for (int i=0; i<list.size(); i++) result[i] = list.get(i);
        return result;
    }

    public static void init() {
        load();
        VisionShulkerTooltip.init();
        // Replace only the vanilla crosshair; default behavior is retained when disabled.
        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, original -> (graphics, tracker) -> {
            Minecraft mc = Minecraft.getInstance();
            if (!VisionModClient.enabled || !crosshair || mc.player == null || mc.screen != null) {
                original.render(graphics, tracker);
            } else {
                drawCrosshair(graphics);
            }
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("visionmod", "extra_hud"), (graphics, tracker) -> {
            Minecraft mc = Minecraft.getInstance();
            if (!VisionModClient.enabled || mc.player == null || mc.level == null ||
                !VisionHudLayout.hudVisible(mc)) return;
            int y=12;
            if(cps){
                try(var b=VisionHudLayout.draw(graphics,VisionHudLayout.Widget.CPS,12,y,90,31)){
                    VisionHudTheme.panel(graphics,b.x(),b.y(),b.width(),b.height(),VisionMenuTheme.CYAN);
                    VisionFonts.draw(graphics,mc.font,"CPS",b.x()+10,b.y()+11,VisionMenuTheme.MUTED);
                    String value=Integer.toString(clickRate());
                    VisionFonts.draw(graphics,mc.font,value,b.x()+b.width()-VisionFonts.width(mc.font,value)-10,b.y()+11,VisionMenuTheme.WHITE);
                    y+=38;
                }
            }
            if(hungerHud){
                var food=mc.player.getFoodData();
                try(var b=VisionHudLayout.draw(graphics,VisionHudLayout.Widget.FOOD,12,y,146,39)){
                    VisionHudTheme.panel(graphics,b.x(),b.y(),b.width(),b.height(),0xFFF1CA90);
                    graphics.renderItem(FOOD_ICON,b.x()+8,b.y()+10);
                    VisionFonts.draw(graphics,mc.font,"Еда "+food.getFoodLevel()+" / 20",b.x()+31,b.y()+8,0xFFF4D6A4);
                    VisionFonts.draw(graphics,mc.font,"Насыщение "+Math.round(food.getSaturationLevel()*10)/10f,b.x()+31,b.y()+22,VisionMenuTheme.MUTED);
                    y+=46;
                }
            }
            if(armorHud){
                try(var b=VisionHudLayout.draw(graphics,VisionHudLayout.Widget.ARMOR,12,y,112,37)){
                    VisionHudTheme.panel(graphics,b.x(),b.y(),b.width(),b.height(),0xFF8FE2CA);
                    for(int i=0;i<ARMOR_SLOTS.length;i++){
                        ItemStack item=mc.player.getItemBySlot(ARMOR_SLOTS[i]);int xx=b.x()+10+i*24;
                        if(item.isEmpty()){VisionHudTheme.round(graphics,xx,b.y()+9,17,17,3,0xFF30364A);continue;}
                        graphics.renderItem(item,xx,b.y()+7);
                        float wear=item.isDamageableItem()?1-item.getDamageValue()/(float)Math.max(1,item.getMaxDamage()):1;
                        VisionHudTheme.meter(graphics,xx,b.y()+27,16,3,wear,EffectMath.blend(0xFFFF829B,0xFF8FE2CA,wear));
                    }
                    y+=44;
                }
            }
            if(shulkerHud){
                ItemStack held=mc.player.getMainHandItem();
                if(held.getItem() instanceof BlockItem block&&block.getBlock() instanceof ShulkerBoxBlock){
                    ItemContainerContents stored=held.get(DataComponents.CONTAINER);int stacks=0,total=0;
                    if(stored!=null)for(ItemStack item:stored.nonEmptyItems()){stacks++;total+=item.getCount();}
                    try(var b=VisionHudLayout.draw(graphics,VisionHudLayout.Widget.SHULKER,12,y,170,55)){
                        VisionHudTheme.panel(graphics,b.x(),b.y(),b.width(),b.height(),VisionMenuTheme.PURPLE);
                        VisionFonts.draw(graphics,mc.font,"Шалькер · "+stacks+" / 27",b.x()+10,b.y()+8,0xFFD9C7FF);
                        if(stored!=null){int n=0;for(ItemStack item:stored.nonEmptyItems()){
                            if(n==7)break;graphics.renderItem(item,b.x()+10+n*21,b.y()+25);n++;
                        }}
                        if(stacks==0)VisionFonts.draw(graphics,mc.font,"Пусто",b.x()+10,b.y()+28,VisionMenuTheme.MUTED);
                    }
                }
            }
        });

    }

    private static void drawCrosshair(GuiGraphics g) {
        int cx = g.guiWidth()/2, cy = g.guiHeight()/2;
        int step = crosshairSize;
        int left = cx - (crosshairGrid/2)*step;
        int top = cy - (crosshairGrid/2)*step;
        int[] snapshot = runs;
        for(int pass=VisionAdvanced.crosshairOutline?0:1;pass<2;pass++)for(int i=0;i<snapshot.length;i+=3){
            int x=left+snapshot[i]*step,y=top+snapshot[i+1]*step;
            if(pass==0)g.fill(x-1,y-1,x+snapshot[i+2]*step+1,y+step+1,0x95070A15);
            else g.fill(x,y,x+snapshot[i+2]*step,y+step,crosshairColor);
        }
    }

    public static void clicked(boolean attack,boolean use) {
        if (!VisionModClient.enabled) return;
        long now = System.nanoTime();
        if (cps) record(CLICKS,now);
        if (CombatModule.KEYS.active()) {
            if (attack) record(ATTACKS,now);
            if (use) record(USES,now);
        }
    }

    private static void record(Deque<Long> times,long now) {
        times.addLast(now);
        if (times.size() > 100) times.removeFirst();
    }

    private static int clickRate() { return count(CLICKS); }
    static int clickRate(boolean attack) { return count(attack ? ATTACKS : USES); }
    private static int count(Deque<Long> times) {
        long cutoff = System.nanoTime() - 1_000_000_000L;
        while (!times.isEmpty() && times.peekFirst() < cutoff) times.removeFirst();
        return times.size();
    }

    public static void toggle(int index) {
        switch (index) {
            case 0 -> cps = !cps;
            case 1 -> armorHud = !armorHud;
            case 2 -> hungerHud = !hungerHud;
            case 3 -> crosshair = !crosshair;
            case 4 -> zoom = !zoom;
            case 5 -> fastScroll = !fastScroll;
            case 6 -> targetOutline = !targetOutline;
            case 7 -> {
                snow = !snow;
                if (!snow) VisionAmbientParticles.clearType(VisionAmbientParticles.SNOW_KIND);
            }
            case 8 -> {
                hearts = !hearts;
                if (!hearts) VisionAmbientParticles.clearType(VisionAmbientParticles.HEART_KIND);
            }
            case 9 -> shulkerHud = !shulkerHud;
            case 10 -> arrowHitSound = !arrowHitSound;
            case 11 -> smallSword = !smallSword;
            case 12 -> smallShield = !smallShield;
            case 13 -> smallTotem = !smallTotem;
            case 14 -> lowFire = !lowFire;
            case 15 -> shulkerTooltip = !shulkerTooltip;
            default -> { return; }
        }
        save();
        VisionPerformance.custom();
    }

    public static boolean enabled(int index) {
        return switch (index) {
            case 0 -> cps;
            case 1 -> armorHud;
            case 2 -> hungerHud;
            case 3 -> crosshair;
            case 4 -> zoom;
            case 5 -> fastScroll;
            case 6 -> targetOutline;
            case 7 -> snow;
            case 8 -> hearts;
            case 9 -> shulkerHud;
            case 10 -> arrowHitSound;
            case 11 -> smallSword;
            case 12 -> smallShield;
            case 13 -> smallTotem;
            case 14 -> lowFire;
            case 15 -> shulkerTooltip;
            default -> false;
        };
    }

    public static void cycleCrosshairColor() {
        crosshairColor = nextColor(crosshairColor);
        save();
    }
    public static void cycleOutlineColor() {
        outlineColor = nextColor(outlineColor);
        save();
    }
    private static int nextColor(int current) {
        int[] choices = {0xFF48E7F6, 0xFFFF78CB, 0xFFFFD166, 0xFF65F0B2, 0xFFFFFFFF, 0xFFAC79FF};
        for (int i = 0; i < choices.length; i++) if (choices[i] == current) return choices[(i+1)%choices.length];
        return choices[0];
    }
    public static void cycleAmbientStyle() {
        ambientStyle = 1 - ambientStyle;
        save();
    }
    public static void cycleAmbientDensity() {
        ambientDensity = ambientDensity % 3 + 1;
        save();
    }
    public static String ambientStyleLabel() { return ambientStyle == 0 ? "WORLD" : "CAMERA"; }
    public static String ambientDensityLabel() {
        return switch (ambientDensity) { case 1 -> "LOW"; case 3 -> "HIGH"; default -> "MEDIUM"; };
    }

    public static void cycleZoom() {
        zoomFactor = zoomFactor == .35f ? .5f : zoomFactor == .5f ? .2f : .35f;
        save();
    }

    public static void load() {
        if (!Files.isRegularFile(FILE)) return;
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(FILE)) {
            p.load(in);
            cps = value(p, "cps", cps); armorHud = value(p, "armorHud", armorHud);
            hungerHud = value(p, "hungerHud", hungerHud); crosshair = value(p, "crosshair", crosshair);
            zoom = value(p, "zoom", zoom); fastScroll = value(p, "fastScroll", fastScroll);
            targetOutline = value(p, "targetOutline", targetOutline); snow = value(p, "snow", snow);
            hearts = value(p, "hearts", hearts); shulkerHud = value(p, "shulkerHud", shulkerHud);
            ambientStyle = Math.max(0, Math.min(1, Integer.parseInt(p.getProperty("ambientStyle", "0"))));
            ambientDensity = Math.max(1, Math.min(3, Integer.parseInt(p.getProperty("ambientDensity", "2"))));
            shulkerTooltip = value(p, "shulkerTooltip", shulkerTooltip);
            arrowHitSound = value(p, "arrowHitSound", arrowHitSound);
            smallSword = value(p, "smallSword", smallSword);
            smallShield = value(p, "smallShield", smallShield);
            smallTotem = value(p, "smallTotem", smallTotem);
            lowFire = value(p, "lowFire", lowFire);
            FreeLook.smooth = value(p, "freeLookSmooth", FreeLook.smooth);
            FreeLook.enabled = value(p, "freeLookEnabled", FreeLook.enabled);
            String savedPattern = p.getProperty("crosshairPixels");
            if (validPixelString(savedPattern)) applyPixels(savedPattern);
            crosshairSize = Math.max(1, Math.min(4,
                Integer.parseInt(p.getProperty("crosshairSize", "2"))));
            crosshairColor = color(p, "crosshairColor", crosshairColor);
            outlineColor = color(p, "outlineColor", outlineColor);
            float z = Float.parseFloat(p.getProperty("zoomFactor", Float.toString(zoomFactor)));
            if (z == .2f || z == .35f || z == .5f) zoomFactor = z;
        } catch (Exception e) {
            System.err.println("[VisionMod] Could not load extra settings: " + e);
        }
    }
    private static boolean value(Properties p, String key, boolean def) {
        String value = p.getProperty(key);
        if ("true".equalsIgnoreCase(value)) return true;
        if ("false".equalsIgnoreCase(value)) return false;
        return def;
    }
    private static int color(Properties p, String key, int def) {
        try { return (int) Long.parseLong(p.getProperty(key), 16) | 0xFF000000; }
        catch (RuntimeException e) { return def; }
    }
    public static void save() {
        Properties p = new Properties();
        p.setProperty("cps", Boolean.toString(cps)); p.setProperty("armorHud", Boolean.toString(armorHud));
        p.setProperty("hungerHud", Boolean.toString(hungerHud)); p.setProperty("crosshair", Boolean.toString(crosshair));
        p.setProperty("zoom", Boolean.toString(zoom)); p.setProperty("fastScroll", Boolean.toString(fastScroll));
        p.setProperty("targetOutline", Boolean.toString(targetOutline)); p.setProperty("snow", Boolean.toString(snow));
        p.setProperty("hearts", Boolean.toString(hearts)); p.setProperty("shulkerHud", Boolean.toString(shulkerHud));
        p.setProperty("ambientStyle", Integer.toString(ambientStyle));
        p.setProperty("ambientDensity", Integer.toString(ambientDensity));
        p.setProperty("freeLookSmooth", Boolean.toString(FreeLook.smooth));
        p.setProperty("freeLookEnabled", Boolean.toString(FreeLook.enabled));
        p.setProperty("shulkerTooltip", Boolean.toString(shulkerTooltip));
        p.setProperty("arrowHitSound", Boolean.toString(arrowHitSound));
        p.setProperty("smallSword", Boolean.toString(smallSword));
        p.setProperty("smallShield", Boolean.toString(smallShield));
        p.setProperty("smallTotem", Boolean.toString(smallTotem));
        p.setProperty("lowFire", Boolean.toString(lowFire));
        p.setProperty("crosshairColor", Integer.toHexString(crosshairColor));
        p.setProperty("crosshairPixels", pixels());
        p.setProperty("crosshairSize", Integer.toString(crosshairSize));
        p.setProperty("crosshairGrid", Integer.toString(crosshairGrid));
        p.setProperty("outlineColor", Integer.toHexString(outlineColor));
        p.setProperty("zoomFactor", Float.toString(zoomFactor));
        try {
            Files.createDirectories(FILE.getParent());
            try (OutputStream out = Files.newOutputStream(FILE)) { p.store(out, "Vision Mod optional client enhancements"); }
        } catch (Exception e) { System.err.println("[VisionMod] Could not save extra settings: " + e); }
    }
}
