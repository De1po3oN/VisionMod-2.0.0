package com.visionmod;

import java.util.LinkedHashMap;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Read-only combat indicators. A held item changing is never counted as a pop. */
public final class VisionWarnings {
    private static final int ALERT_TICKS = 100, FOCUS_TICKS = 160;
    private static final int GOLD = 0xF5D6B47F, RED = VisionHudTheme.ROSE, WHITE = VisionHudTheme.TEXT;
    private static final ItemStack ICON = Items.TOTEM_OF_UNDYING.getDefaultInstance();
    private static final LinkedHashMap<UUID, Integer> counts = new LinkedHashMap<>(16, .75f, true);
    private static ClientLevel level;
    private static LivingEntity recent;
    private static int focusTicks, warningTicks, remaining, reserve = -1;

    private VisionWarnings() {}

    private static void resetCounter() {
        counts.clear();
        recent = null;
        focusTicks = 0;
    }

    private static void resetWarning() {
        warningTicks = remaining = 0;
        reserve = -1;
    }

    static void clear() {
        resetCounter();
        resetWarning();
        level = null;
    }

    private static void syncLevel(Minecraft mc) {
        if (level != mc.level) {
            clear();
            level = mc.level;
        }
    }

    public static int pops(Player player) {
        return CombatModule.TOTEMS.active() && player.level() == level
            ? counts.getOrDefault(player.getUUID(), 0) : 0;
    }

    public static void popped(Minecraft mc, LivingEntity entity) {
        if (mc.player == null || entity.level() != mc.level) return;
        if (entity != mc.player && (entity.isInvisible() || entity.isSpectator())) return;
        syncLevel(mc);
        if (CombatModule.TOTEMS.active()) {
            counts.merge(entity.getUUID(), 1, Integer::sum);
            if (counts.size() > 128) {
                var iterator = counts.keySet().iterator();
                if (iterator.next().equals(mc.player.getUUID())) iterator.next();
                iterator.remove();
            }
            if (entity != mc.player) {
                recent = entity;
                focusTicks = FOCUS_TICKS;
            }
        }
        if (entity == mc.player && CombatModule.TOTEM_WARNING.active()) {
            warningTicks = ALERT_TICKS;
            scanInventory(mc.player);
        }
    }

    private static void scanInventory(Player player) {
        Inventory inv = player.getInventory();
        remaining = player.getOffhandItem().is(Items.TOTEM_OF_UNDYING) ? player.getOffhandItem().getCount() : 0;
        reserve = -1;
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            ItemStack item = inv.getItem(i);
            if (!item.is(Items.TOTEM_OF_UNDYING)) continue;
            remaining += item.getCount();
            if (reserve < 0 && i != inv.getSelectedSlot()) reserve = i;
        }
    }

    static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            clear();
            return;
        }
        syncLevel(mc);
        if (!CombatModule.TOTEMS.active()) resetCounter();
        else if (recent != null && (--focusTicks <= 0 || !recent.isAlive() || recent.isInvisible()
            || recent.isSpectator() || recent.isRemoved())) recent = null;

        if (!CombatModule.TOTEM_WARNING.active() || !mc.player.isAlive() || mc.player.isSpectator()) resetWarning();
        else if (warningTicks > 0) {
            if (--warningTicks == 0) resetWarning();
            else scanInventory(mc.player); // container sync can arrive after the event
        }
    }

    static boolean lowDurability(ItemStack stack, int threshold) {
        return stack.isDamageableItem() && (long)(stack.getMaxDamage() - stack.getDamageValue()) * 100
                <= (long)stack.getMaxDamage() * threshold;
    }

    public static void highlight(GuiGraphics g, Slot slot) {
        if (reserve < 0 || !CombatModule.TOTEM_WARNING.active()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.level == level && slot.container == mc.player.getInventory()
                && slot.getContainerSlot() == reserve && slot.getItem().is(Items.TOTEM_OF_UNDYING))
            g.renderOutline(slot.x - 1, slot.y - 1, 18, 18, GOLD);
    }

    static void render(GuiGraphics g, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || level != mc.level || !VisionHudLayout.hudVisible(mc)) return;
        if (CombatModule.TOTEMS.active()) drawCounter(mc, g);
        if (CombatModule.TOTEM_WARNING.active() && (warningTicks > 0 || VisionHudLayout.chatOpen(mc))) drawWarning(mc, g);
    }

    private static void drawCounter(Minecraft mc, GuiGraphics g) {
        LivingEntity target = VisionCombatTracker.crosshairTarget(mc);
        if (target == null || target.isSpectator() || target == mc.player) target = recent;
        if (target != null && (target.isInvisible() || target.isRemoved() || !target.isAlive())) target = null;
        String mine = "Я  " + pops(mc.player);
        String count = target == null ? "—" : Integer.toString(counts.getOrDefault(target.getUUID(), 0));
        String label = target == null ? "Цель" : target.getName().getString();
        int divider = 28 + VisionFonts.width(mc.font, mine);
        int right = 7 + VisionFonts.width(mc.font, count);
        int w = Math.max(106, divider + 69 + right);
        try (var box = VisionHudLayout.draw(g, VisionHudLayout.Widget.TOTEMS,
                g.guiWidth() - w - 9, 36, w, 22)) {
            VisionHudTheme.panel(g, 0, 0, w, box.height(), GOLD);
            g.renderItem(ICON, 3, 3);
            VisionFonts.draw(g, mc.font, mine, 21, 7, GOLD);
            g.fill(divider, 6, divider + 1, 16, 0x46CFD6E4);
            VisionHudTheme.text(g, mc.font, label, divider + 7, 7, w - divider - right - 11, 0xEAC2CBDC);
            VisionFonts.draw(g, mc.font, count, w - right, 7, WHITE);
        }
    }

    private static void drawWarning(Minecraft mc, GuiGraphics g) {
        boolean hotbar = reserve >= 0 && Inventory.isHotbarSlot(reserve);
        if (hotbar) g.renderOutline(g.guiWidth() / 2 - 90 + reserve * 20, g.guiHeight() - 22, 20, 20, GOLD);
        String where = reserve < 0 ? "в руке" : hotbar ? "слот " + (reserve + 1)
            : "ряд " + (reserve / 9) + ", слот " + (reserve % 9 + 1);
        String detail = warningTicks == 0 ? "Запас и номер слота" : remaining == 0 ? "Тотемов больше нет" : "Осталось " + remaining + " · " + where;
        int accent = warningTicks > 0 && remaining == 0 ? RED : GOLD;
        int w = Math.max(122, 32 + VisionFonts.width(mc.font, detail));
        try (var box = VisionHudLayout.draw(g, VisionHudLayout.Widget.TOTEM_WARNING,
                (g.guiWidth() - w) / 2, 27, w, 32)) {
            VisionHudTheme.panel(g, 0, 0, w, box.height(), accent);
            g.renderItem(ICON, 5, 7);
            VisionFonts.draw(g, mc.font, warningTicks == 0 ? "Totem Warning" : "Тотем сработал", 25, 4, accent);
            VisionFonts.draw(g, mc.font, detail, 25, 15, WHITE);
            VisionHudTheme.meter(g, 7, 26, w - 14, 2, warningTicks / (float) ALERT_TICKS, accent);
        }
    }

    static int reserveSlot() { return reserve; }
    static int remaining() { return remaining; }
    static int damagedCount() { return VisionArmorHud.damagedCount(Minecraft.getInstance().player); }
}
