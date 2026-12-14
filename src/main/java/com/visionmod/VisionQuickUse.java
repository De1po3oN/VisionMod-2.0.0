package com.visionmod;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

public final class VisionQuickUse {
    private VisionQuickUse() {}

    private static boolean ready(Minecraft mc) {
        return VisionModClient.enabled && mc.screen == null && mc.level != null && mc.player != null
            && mc.player.isAlive() && !mc.player.isSpectator() && !mc.player.isUsingItem()
            && !mc.player.isHandsBusy();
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
