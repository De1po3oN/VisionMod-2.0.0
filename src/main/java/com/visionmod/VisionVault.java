package com.visionmod;

import com.visionmod.mixin.VaultSharedAccess;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.Properties;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.VaultBlock;
import net.minecraft.world.level.block.entity.vault.VaultBlockEntity;
import net.minecraft.world.level.block.entity.vault.VaultState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** Use the held key on the targeted, eligible vault once a selected display item appears. */
final class VisionVault {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("visionmod/ominous-vault.properties");
    private static EnumSet<VaultReward> rewards = EnumSet.noneOf(VaultReward.class);
    private static boolean enabled;
    private static ClientLevel level;
    private static BlockPos attempted;
    private static long nextUse;

    static boolean enabled() { return enabled; }
    static boolean selected(VaultReward reward) { return rewards.contains(reward); }
    static String selection() { return rewards.stream().map(Enum::name).collect(Collectors.joining(",")); }

    static EnumSet<VaultReward> parse(String text) {
        var result = EnumSet.noneOf(VaultReward.class);
        if (!text.isBlank()) for (String name : text.split(",")) result.add(VaultReward.valueOf(name));
        return result;
    }

    static void configure(boolean on, EnumSet<VaultReward> selection) {
        enabled = on;
        rewards = selection.clone();
        save();
    }

    static void toggle() {
        enabled = !enabled;
        attempted = null;
        save();
    }

    static void toggle(VaultReward reward) {
        if (!rewards.remove(reward)) rewards.add(reward);
        save();
    }

    static void init() {
        if (Files.isRegularFile(FILE)) {
            try (var input = Files.newInputStream(FILE)) {
                var p = new Properties();
                p.load(input);
                rewards = parse(p.getProperty("rewards", ""));
                enabled = Boolean.parseBoolean(p.getProperty("enabled", "false"));
            } catch (IOException | IllegalArgumentException ex) {
                System.err.println("[VisionMod] Vault settings: " + ex.getMessage());
            }
        }
        ClientTickEvents.END_CLIENT_TICK.register(VisionVault::tick);
    }

    private static void save() {
        var p = new Properties();
        p.setProperty("enabled", Boolean.toString(enabled));
        p.setProperty("rewards", selection());
        try {
            Files.createDirectories(FILE.getParent());
            try (var out = Files.newOutputStream(FILE)) { p.store(out, "Ominous vault"); }
        } catch (IOException ex) { System.err.println("[VisionMod] Vault settings: " + ex.getMessage()); }
    }

    private static void tick(Minecraft mc) {
        if (level != mc.level) {
            level = mc.level;
            attempted = null;
            nextUse = 0;
        }
        if (!VisionModClient.enabled || !enabled || rewards.isEmpty() || level == null || mc.player == null
            || mc.gameMode == null || mc.screen != null || !mc.isWindowActive() || mc.isPaused()
            || !mc.player.isAlive() || mc.player.isSpectator() || mc.player.isUsingItem()
            || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            attempted = null;
            return;
        }

        BlockPos pos = hit.getBlockPos();
        if (!pos.equals(attempted)) attempted = null;
        double reach = mc.player.blockInteractionRange();
        if (attempted != null || level.getGameTime() < nextUse
            || mc.player.getEyePosition().distanceToSqr(hit.getLocation()) > reach*reach) return;
        var state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof VaultBlock) || !state.getValue(VaultBlock.OMINOUS)
            || state.getValue(VaultBlock.STATE) != VaultState.ACTIVE
            || !(level.getBlockEntity(pos) instanceof VaultBlockEntity vault)) return;

        InteractionHand hand;
        if (mc.player.getMainHandItem().is(Items.OMINOUS_TRIAL_KEY)) hand = InteractionHand.MAIN_HAND;
        else if (mc.player.getOffhandItem().is(Items.OMINOUS_TRIAL_KEY)) hand = InteractionHand.OFF_HAND;
        else return;
        if (mc.player.getCooldowns().isOnCooldown(mc.player.getItemInHand(hand)) || mc.player.isSecondaryUseActive()) return;
        var shared = vault.getSharedData();
        if (!((Object)shared instanceof VaultSharedAccess access)
            || !access.visionmod$connectedPlayers().contains(mc.player.getUUID())) return;
        var display = shared.getDisplayItem();
        if (display.isEmpty() || rewards.stream().noneMatch(reward -> reward.matches(display))) return;

        attempted = pos.immutable();
        nextUse = level.getGameTime() + 10;
        var result = mc.gameMode.useItemOn(mc.player, hand, hit);
        if (result.consumesAction()) mc.player.swing(hand);
    }
}
