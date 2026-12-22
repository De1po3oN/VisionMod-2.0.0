package com.visionmod;

import com.visionmod.mixin.ShieldCooldownAccess;
import com.visionmod.mixin.ShieldDeadlineAccess;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.phys.EntityHitResult;
import static com.visionmod.VisionHudTheme.*;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;

/** Read-only combat instruments. Use the same layout scopes as the chat HUD editor. */
final class VisionStatsHud {
    private static final ItemStack SHIELD_ICON = new ItemStack(Items.SHIELD);
    private static ItemStack shield = SHIELD_ICON;
    private static final List<MobEffectInstance> effects = new ArrayList<>();
    private static final Comparator<MobEffectInstance> EFFECT_ORDER =
        Comparator.comparing(MobEffectInstance::getDescriptionId);

    private VisionStatsHud() {}

    static void init() {
        // Only hide the vanilla strip on frames where Vision is actually showing the timers.
        HudElementRegistry.replaceElement(VanillaHudElements.STATUS_EFFECTS, original -> (g,t) -> {
            if (!showTimers(Minecraft.getInstance()) || effects.isEmpty()) original.render(g,t);
        });
    }

    private static boolean showTimers(Minecraft mc) {
        return CombatModule.EFFECTS.active() && mc.level != null && mc.player != null
            && mc.player.isAlive() && !mc.player.isSpectator() && VisionHudLayout.hudVisible(mc);
    }

    static void clear() {
        effects.clear();
        shield = SHIELD_ICON;
    }

    static void tick(Minecraft mc) {
        effects.clear();
        if (mc.level == null || mc.player == null || mc.player.isSpectator()) {
            clear();
            return;
        }
        if (CombatModule.EFFECTS.active()) {
            for (var effect : mc.player.getActiveEffects()) {
                if (effect.showIcon()) effects.add(effect);
            }
            // Stable positions, even as a potion expires or gets refreshed.
            effects.sort(EFFECT_ORDER);
        }
        if (!CombatModule.SHIELD.active()) {
            shield = SHIELD_ICON;
            return;
        }
        // Keep a copy with the server's cooldown group even if the player switches slots.
        var stack = mc.player.getOffhandItem().is(Items.SHIELD)
            ? mc.player.getOffhandItem() : mc.player.getMainHandItem();
        if (stack.is(Items.SHIELD)) {
            if (!ItemStack.isSameItemSameComponents(shield, stack)) shield = stack.copy();
        } else if (!mc.player.getCooldowns().isOnCooldown(shield)) {
            shield = SHIELD_ICON;
        }
    }

    static void render(GuiGraphics g, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.player.isSpectator() || !VisionHudLayout.hudVisible(mc)) return;
        if (CombatModule.FPS.active()) drawPerformance(g, mc);
        if (CombatModule.KEYS.active()) drawKeys(g, mc);
        if (showTimers(mc)) drawEffects(g, mc);
        if (CombatModule.SHIELD.active()) drawShield(g, mc, partialTick);
        if (CombatModule.MACE.active()) drawMace(g, mc);
    }

    private static void drawPerformance(GuiGraphics g, Minecraft mc) {
        var info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
        int ping = info == null ? -1 : info.getLatency();
        String latency = mc.isLocalServer() ? "Локально" : ping < 0 ? "— мс" : ping + " мс";
        int accent = !mc.isLocalServer() && ping > 150 ? ROSE : MINT;
        try (var b = VisionHudLayout.draw(g, VisionHudLayout.Widget.FPS, 8, 8, 126, 19)) {
            VisionHudTheme.panel(g, 0, 0, b.width(), b.height(), 0xFFADB9D9);
            VisionHudTheme.text(g, mc.font, mc.getFps() + " FPS", 7, 5, 43, TEXT);
            for (int i = 0; i < 3; i++) g.fill(54 + i*3, 10 - 2*i, 56 + i*3, 13, accent);
            VisionHudTheme.text(g, mc.font, latency, 66, 5, 55, SUBTLE);
        }
    }

    private static void drawKeys(GuiGraphics g, Minecraft mc) {
        var keys = mc.options;
        try (var b = VisionHudLayout.draw(g, VisionHudLayout.Widget.KEYS, 10, g.guiHeight()-131, 76, 67)) {
            key(g, mc, keys.keyUp, "W", 26, 0, 24, -1);
            key(g, mc, keys.keyLeft, "A", 0, 19, 24, -1);
            key(g, mc, keys.keyDown, "S", 26, 19, 24, -1);
            key(g, mc, keys.keyRight, "D", 52, 19, 24, -1);
            key(g, mc, keys.keyAttack, "ЛКМ", 0, 38, 37, VisionExtras.clickRate(true));
            key(g, mc, keys.keyUse, "ПКМ", 39, 38, 37, VisionExtras.clickRate(false));
            boolean jump = pressed(mc, keys.keyJump);
            glassKey(g, 0, 57, b.width(), 10, jump);
            round(g, 24, 61, 28, 2, 1, jump ? 0xE2F0F5FF : 0xACCBD5E4);
        }
    }

    private static boolean pressed(Minecraft mc, KeyMapping key) {
        return mc.isWindowActive() && mc.screen == null && key.isDown();
    }

    private static void key(GuiGraphics g, Minecraft mc, KeyMapping key, String label, int x, int y, int w, int cps) {
        if (!key.isDefault()) {
            label = switch (key.saveString()) {
                case "key.mouse.left" -> "ЛКМ";
                case "key.mouse.right" -> "ПКМ";
                case "key.mouse.middle" -> "СКМ";
                default -> key.isUnbound() ? "—" : key.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
            };
        }
        boolean down = pressed(mc, key);
        glassKey(g, x, y, w, 17, down);
        int color = down ? 0xFFF2F5FF : 0xE9E0E7F1;
        if (cps < 0) {
            int offset = Math.max(2, (w - VisionFonts.width(mc.font, label))/2);
            VisionFonts.fit(g, mc.font, label, x+offset, y+5, w-offset-1, color);
        } else {
            // Reserve room for the rate even if the player remaps the button.
            String rate = Integer.toString(cps);
            int right = x+w-3-VisionFonts.width(mc.font, rate);
            int room = right-x-5;
            float size = Math.clamp(room/(float)Math.max(1, VisionFonts.width(mc.font,label)), .72f, 1f);
            g.pose().pushMatrix();
            g.pose().translate(x+3,y+5+(1-size)*4);
            g.pose().scale(size,size);
            VisionFonts.fit(g, mc.font, label, 0, 0, (int)Math.ceil(room/size), color);
            g.pose().popMatrix();
            VisionFonts.draw(g, mc.font, rate, right, y+5, cps == 0 ? 0xCDBEC8D9 : 0xF5D4E1F7);
        }
    }

    static int shieldTicks(Minecraft mc) {
        var cooldowns = mc.player.getCooldowns();
        if (cooldowns instanceof ShieldCooldownAccess clock) {
            var entry = clock.visionmod$cooldowns().get(cooldowns.getCooldownGroup(shield));
            if (entry instanceof ShieldDeadlineAccess timer)
                return Math.max(0, timer.visionmod$endTime() - clock.visionmod$tickCount());
        }
        return 0;
    }

    private static void drawShield(GuiGraphics g, Minecraft mc, float partialTick) {
        float remaining = mc.player.getCooldowns().getCooldownPercent(shield, partialTick);
        boolean held = mc.player.isHolding(Items.SHIELD);
        if (!held && remaining <= 0 && !VisionHudLayout.chatOpen(mc)) return;
        int ticks = shieldTicks(mc);
        String status = ticks > 0 ? seconds(ticks, mc.level.tickRateManager().tickrate())
            : remaining > 0 ? "Зарядка" : !held ? "—" : mc.player.isBlocking() ? "Блок" : "Готов";
        int color = remaining > 0 ? ROSE : held ? MINT : 0xFFADB9D9;
        try (var b = VisionHudLayout.draw(g, VisionHudLayout.Widget.SHIELD,
            g.guiWidth()-100, g.guiHeight()-90, 92, 24)) {
            VisionHudTheme.panel(g, 0, 0, b.width(), b.height(), color);
            g.renderItem(shield, 4, 4);
            VisionFonts.draw(g, mc.font, "Щит", 24, 5, TEXT);
            VisionHudTheme.text(g, mc.font, status, 46, 5, 42, color);
            VisionHudTheme.meter(g, 24, 16, 61, 3, 1-remaining, color);
        }
    }

    private static String seconds(int ticks, float rate) {
        int tenths = (int)Math.ceil(ticks * 10.0 / rate);
        return tenths/10 + "," + tenths%10 + " с";
    }

    static String duration(MobEffectInstance effect, float rate) {
        if (effect.isInfiniteDuration()) return "∞";
        int time = (int)Math.ceil(effect.getDuration() / (double)rate);
        if (time < 10) return seconds(effect.getDuration(), rate);
        String minutes = time >= 3600
            ? time/3600 + (time/60%60 < 10 ? ":0" : ":") + time/60%60
            : Integer.toString(time/60);
        return minutes + (time%60 < 10 ? ":0" : ":") + time%60;
    }

    private static void drawEffects(GuiGraphics g, Minecraft mc) {
        if (effects.isEmpty() && !VisionHudLayout.chatOpen(mc)) return;
        int count = Math.max(1, effects.size());
        float rate = mc.level.tickRateManager().tickrate();
        int cell = 47;
        for (var effect : effects) {
            int level = effect.getAmplifier() > 0 ? VisionFonts.width(mc.font, Integer.toString(effect.getAmplifier()+1)) : 0;
            int timer = effect.getDuration() >= 3599*rate ? VisionFonts.width(mc.font,duration(effect,rate)) : 24;
            cell = Math.max(cell, 20 + (int)Math.ceil(level*.75 + timer*.88));
        }
        int columns = Math.min(count, Math.clamp((g.guiWidth()-24)/cell, 1, 7));
        int width = columns * cell, height = Math.ceilDiv(count, columns)*16;
        try (var b = VisionHudLayout.draw(g, VisionHudLayout.Widget.EFFECTS,
            (g.guiWidth()-width)/2, g.guiHeight()-height-65, width, height)) {
            for (int i=0; i<count; i++) {
                int x = 2 + i%columns*cell, y = 2 + i/columns*16;
                var effect = effects.isEmpty() ? null : effects.get(i);
                var type = effect == null ? MobEffects.SPEED : effect.getEffect();
                boolean ending = effect != null && !effect.isInfiniteDuration() && effect.getDuration() <= 5*rate;
                var sprite = Gui.getMobEffectSprite(type);
                g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y+1, 12, 12, 0x790B1020);
                g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, 12, 12, 0xDCE2E6EE);
                x += 13;
                if (effect != null && effect.getAmplifier() > 0) {
                    String amp = Integer.toString(effect.getAmplifier()+1);
                    g.pose().pushMatrix();
                    g.pose().translate(x,y);
                    g.pose().scale(.75f,.75f);
                    floating(g, mc.font, amp, 0, 0, 0xE6C7D1E8);
                    g.pose().popMatrix();
                    x += (int)Math.ceil(VisionFonts.width(mc.font, amp)*.75)+1;
                }
                g.pose().pushMatrix();
                g.pose().translate(x+1,y+3);
                g.pose().scale(.88f,.88f);
                floating(g, mc.font, effect == null ? "—" : duration(effect, rate), 0, 0,
                    ending ? 0xF4E0B095 : 0xE2D6DCE5);
                g.pose().popMatrix();
            }
        }
    }

    // Vanilla applies enchantments and armor reductions on the server. Only show the base bonus.
    static float smashBonus(Player player) {
        return Items.MACE.getAttackDamageBonus(player, 0, player.damageSources().playerAttack(player));
    }

    private static String decimal(double number) {
        long tenths = Math.round(number*10);
        return tenths/10 + "," + tenths%10;
    }

    private static void drawMace(GuiGraphics g, Minecraft mc) {
        var player = mc.player;
        if (!player.getMainHandItem().is(Items.MACE) && !VisionHudLayout.chatOpen(mc)) return;
        boolean ready = MaceItem.canSmashAttack(player);
        int color = ready ? MINT : 0xFFADB9D9;
        String range = mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity
            ? "До цели " + decimal(player.getEyePosition().distanceTo(hit.getLocation())) + " м"
            : "Радиус " + decimal(player.entityInteractionRange()) + " м";
        try (var b = VisionHudLayout.draw(g, VisionHudLayout.Widget.MACE,
            g.guiWidth()-134, g.guiHeight()-129, 126, 33)) {
            VisionHudTheme.panel(g, 0, 0, b.width(), b.height(), color);
            VisionHudTheme.text(g, mc.font, "Падение " + decimal(player.fallDistance) + " м", 7, 5, 73, TEXT);
            VisionHudTheme.text(g, mc.font, "+" + decimal(smashBonus(player)) + " HP", 81, 5, 41, color);
            VisionHudTheme.text(g, mc.font, range, 7, 17, 74, SUBTLE);
            VisionHudTheme.text(g, mc.font, ready ? "Удар" : "> 1,5 м", 81, 17, 41, color);
            VisionHudTheme.meter(g, 7, 27, 112, 2, (float)player.fallDistance / MaceItem.SMASH_ATTACK_FALL_THRESHOLD, color);
        }
    }
}
