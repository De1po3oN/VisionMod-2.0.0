package com.visionmod;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.lwjgl.glfw.GLFW;

/** Only select existing hotbar stacks and adjust the vanilla held-use test. */
public final class VisionQuickUse {
    private static KeyMapping swap;
    private VisionQuickUse() {}

    static void init(KeyMapping.Category category) {
        swap = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.visionmod.pearl_swap",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, category));
    }

    static String swapLabel() {
        return swap == null ? "V" : swap.getTranslatedKeyMessage().getString();
    }

    private static boolean ready(Minecraft mc) {
        return VisionModClient.enabled && mc.screen == null && mc.level != null && mc.player != null
            && mc.player.isAlive() && !mc.player.isSpectator() && !mc.player.isUsingItem()
            && !mc.player.isHandsBusy();
    }

    public static void handleSwap(Minecraft mc) {
        if (swap == null || !swap.consumeClick()) return;
        while (swap.consumeClick()) { /* Coalesce queued key repeats in the same tick. */ }
        if (!VisionAdvanced.pearlClutch || !ready(mc)) return;
        var inv = mc.player.getInventory();
        int pearl = -1, wind = -1;
        for (int i=0; i<9; i++) {
            var stack = inv.getItem(i);
            if (pearl < 0 && stack.is(Items.ENDER_PEARL)) pearl = i;
            if (wind < 0 && stack.is(Items.WIND_CHARGE)) wind = i;
        }
        int next = inv.getSelectedItem().is(Items.ENDER_PEARL) ? wind :
            inv.getSelectedItem().is(Items.WIND_CHARGE) ? pearl : pearl >= 0 ? pearl : wind;
        if (next >= 0) inv.setSelectedSlot(next);
        else mc.player.displayClientMessage(Component.translatable("visionmod.pearl_missing"),true);
    }

    public static boolean canFollowPearl(Minecraft mc, int delay) {
        return delay > 0 && delay < 4 && VisionAdvanced.pearlClutch && ready(mc)
            && mc.player.getMainHandItem().is(Items.WIND_CHARGE)
            && !mc.player.getCooldowns().isOnCooldown(mc.player.getMainHandItem());
    }

    public static int repeatDelay(Minecraft mc, int delay) {
        // 4 is the initial use on this tick. Never submit two uses for a single press.
        if (delay <= 0 || delay >= 4 || !VisionAdvanced.crystalOptimizer || !ready(mc)) return delay;
        var main = mc.player.getMainHandItem();
        var stack = main.isEmpty() ? mc.player.getOffhandItem() : main;
        if (!stack.is(Items.END_CRYSTAL) || mc.player.getCooldowns().isOnCooldown(stack)
            || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType()!=HitResult.Type.BLOCK) return delay;
        var pos = hit.getBlockPos();
        var base = mc.level.getBlockState(pos);
        if (!(base.is(Blocks.OBSIDIAN) || base.is(Blocks.BEDROCK)) || !mc.level.isEmptyBlock(pos.above())) return delay;
        // The game still performs collision, reach and world checks in its normal use path.
        return 0;
    }
}
