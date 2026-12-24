package com.visionmod;

import java.util.EnumSet;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.VaultBlock;
import net.minecraft.world.level.block.entity.vault.VaultBlockEntity;
import net.minecraft.world.level.block.entity.vault.VaultState;
import net.minecraft.world.phys.BlockHitResult;

import static com.visionmod.GuiTestInput.check;

/** Different deterministic display and payout tables exercise a real key use on the server. */
final class VisionVaultGameTest {
    private static final BlockPos POS = new BlockPos(20,-59,21);
    private static void place(TestSingleplayerContext world, boolean ominous, String display, String loot) {
        world.getServer().runCommand("setblock 20 -59 21 air");
        world.getServer().runCommand("setblock 20 -59 21 minecraft:vault[ominous="+ominous+"]"
            + "{config:{loot_table:'"+loot+"',override_loot_table_to_display:'"+display+"',"
            + "key_item:{id:'minecraft:ominous_trial_key',count:1}}}");
    }

    private static void awaitDisplay(ClientGameTestContext context, VaultReward reward) {
        context.waitFor(mc -> mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(POS)
            && mc.level.getBlockEntity(POS) instanceof VaultBlockEntity vault
            && vault.getBlockState().getValue(VaultBlock.STATE)==VaultState.ACTIVE
            && reward.matches(vault.getSharedData().getDisplayItem()), 200);
    }

    private static ItemStack book(ClientLevel level, ResourceKey<Enchantment> enchantment) {
        var stack = new ItemStack(Items.ENCHANTED_BOOK);
        stack.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(enchantment),1);
        return stack;
    }

    // Independent examples from reward_ominous_common, rare and unique. The menu
    // icons aren't suitable here because the eight books have identical icons.
    private static void checkTargets(ClientLevel level) {
        var rewards = VaultReward.values();
        for (var shown : rewards) {
            var stack = switch (shown) {
                case WIND_BURST -> book(level,Enchantments.WIND_BURST);
                case BREACH -> book(level,Enchantments.BREACH);
                case DENSITY -> book(level,Enchantments.DENSITY);
                case KNOCKBACK -> book(level,Enchantments.KNOCKBACK);
                case PUNCH -> book(level,Enchantments.PUNCH);
                case SMITE -> book(level,Enchantments.SMITE);
                case LOOTING -> book(level,Enchantments.LOOTING);
                case MULTISHOT -> book(level,Enchantments.MULTISHOT);
                case FLOW_BANNER -> new ItemStack(Items.FLOW_BANNER_PATTERN);
                case FLOW_TRIM -> new ItemStack(Items.FLOW_ARMOR_TRIM_SMITHING_TEMPLATE);
                case CREATOR -> new ItemStack(Items.MUSIC_DISC_CREATOR);
                case HEAVY_CORE -> new ItemStack(Items.HEAVY_CORE);
                case ENCHANTED_GOLDEN_APPLE -> new ItemStack(Items.ENCHANTED_GOLDEN_APPLE);
                case GOLDEN_APPLE -> new ItemStack(Items.GOLDEN_APPLE);
                case DIAMOND_AXE -> new ItemStack(Items.DIAMOND_AXE);
                case DIAMOND_CHESTPLATE -> new ItemStack(Items.DIAMOND_CHESTPLATE);
                case CROSSBOW -> new ItemStack(Items.CROSSBOW);
                case EMERALD -> new ItemStack(Items.EMERALD,3);
                case DIAMOND -> new ItemStack(Items.DIAMOND);
                case EMERALD_BLOCK -> new ItemStack(Items.EMERALD_BLOCK);
                case DIAMOND_BLOCK -> new ItemStack(Items.DIAMOND_BLOCK);
                case IRON_BLOCK -> new ItemStack(Items.IRON_BLOCK);
                case WIND_CHARGE -> new ItemStack(Items.WIND_CHARGE,4);
                case SLOWNESS_ARROW -> PotionContents.createItemStack(Items.TIPPED_ARROW,Potions.STRONG_SLOWNESS);
                case OMINOUS_BOTTLE -> new ItemStack(Items.OMINOUS_BOTTLE);
            };
            for (var target : rewards)
                check(target.matches(stack)==(target==shown),"Selected "+target+" but displayed "+shown);
        }
        for (var invalid : new ItemStack[]{ItemStack.EMPTY, new ItemStack(Items.ENCHANTED_BOOK),
                new ItemStack(Items.GUSTER_BANNER_PATTERN), book(level,Enchantments.MENDING),
                PotionContents.createItemStack(Items.TIPPED_ARROW,Potions.SLOWNESS)}) {
            for (var target : rewards) check(!target.matches(invalid),"Unexpected "+target+" match for "+invalid);
        }
        System.out.println("[VisionMod][VAULT_FILTER] PASS: "+rewards.length*rewards.length
            +" selection/display pairs and "+5*rewards.length+" non-target checks");
    }

    static void run(ClientGameTestContext context, TestSingleplayerContext world) throws Exception {
        boolean enabled = VisionVault.enabled();
        var original = VisionVault.parse(VisionVault.selection());
        var scale = context.computeOnClient(mc -> mc.options.guiScale().get());
        try {
            context.getInput().resizeWindow(1440,900);
            context.runOnClient(mc -> {
                VisionVault.configure(false,EnumSet.noneOf(VaultReward.class));
                mc.setWindowActive(true);
                mc.options.guiScale().set(2);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.getToastManager().clear();
                mc.gui.getChat().clearMessages(false);
            });
            context.waitTicks(3);
            context.setScreen(VisionVaultScreen::new);
            context.waitTicks(2);
            PanelLayout layout = context.computeOnClient(mc -> PanelLayout.of(mc.screen.width,mc.screen.height));
            int left=layout.x()+40, first=layout.bodyTop()+56;
            GuiTestInput.click(context,left,first,0);
            GuiTestInput.click(context,left+layout.rowWidth()+10,first+31,1);
            context.runOnClient(mc -> {
                check(VisionVault.selection().equals("HEAVY_CORE,FLOW_BANNER"), "Right click did not add a second target");
                check(!VaultReward.FLOW_BANNER.label().startsWith("item.minecraft."), "Banner has an untranslated label");
                check(VaultReward.values().length==25, "Missing reward choices");
                checkTargets(mc.level);
                for (var item : new Item[]{Items.FLOW_BANNER_PATTERN, Items.GUSTER_BANNER_PATTERN,
                        Items.WIND_CHARGE, Items.FLOW_ARMOR_TRIM_SMITHING_TEMPLATE}) {
                    var fake = new ItemStack(item);
                    fake.set(DataComponents.CUSTOM_NAME, Component.literal(VaultReward.WIND_BURST.label()));
                    check(!VaultReward.WIND_BURST.matches(fake), "Name matched instead of item "+item);
                }
            });
            GuiTestInput.click(context,left,first+3*31,0);
            GuiTestInput.click(context,left,first+3*31,0);
            GuiTestInput.move(context,3,3);
            context.waitTicks(4);
            context.runOnClient(mc -> check(VisionVault.selection().equals("WIND_BURST"),"Left click retained stale targets"));
            VisualWorldGameTest.capture(context,"44-ominous-vault-rewards");
            context.setScreen(() -> null);
            world.getServer().runCommand("gamemode survival @p");
            world.getServer().runCommand("tp @p 20.5 -60 18.5 0 0");
            world.getServer().runCommand("item replace entity @p weapon.mainhand with minecraft:stick");
            world.getServer().runCommand("item replace entity @p weapon.offhand with minecraft:ominous_trial_key 2");
            context.runOnClient(mc -> VisionVault.configure(true,EnumSet.of(VaultReward.HEAVY_CORE)));
            place(world,false,"minecraft:blocks/heavy_core","minecraft:blocks/diamond_block");
            awaitDisplay(context,VaultReward.HEAVY_CORE);
            context.waitTicks(12);
            check(context.computeOnClient(mc -> mc.player.getOffhandItem().getCount()==2),"Normal vault consumed a key");
            context.runOnClient(mc -> VisionVault.configure(true,EnumSet.of(VaultReward.DIAMOND_BLOCK)));
            place(world,true,"minecraft:blocks/heavy_core","minecraft:blocks/diamond_block");
            awaitDisplay(context,VaultReward.HEAVY_CORE);
            context.waitTicks(14);
            check(context.computeOnClient(mc -> mc.player.getOffhandItem().getCount()==2),"Mismatching display consumed a key");
            context.runOnClient(mc -> VisionVault.toggle(VaultReward.HEAVY_CORE));
            context.waitFor(mc -> mc.player.getOffhandItem().getCount()==1,80);
            context.waitTicks(22);
            world.getServer().runOnServer(server -> check(server.getPlayerList().getPlayers().getFirst()
                .getOffhandItem().getCount()==1,"Server did not process exactly one key"));
            windBurst(context,world);
            System.out.println("[VisionMod][OMINOUS_VAULT] PASS: exclusive and additive selection, both hands, normal vault, wrong book, banner, manual click, Tape Mouse, Wind Burst display and separate Flow payout");
        } finally {
            context.runOnClient(mc -> {
                VisionVault.configure(enabled,original);
                mc.options.guiScale().set(scale);
            });
            context.setScreen(() -> null);
            world.getServer().runCommand("setblock 20 -59 21 air");
        }
    }

    private static void windBurst(ClientGameTestContext c, TestSingleplayerContext world) throws Exception {
        world.getServer().runCommand("item replace entity @p weapon.offhand with minecraft:air");
        world.getServer().runCommand("item replace entity @p weapon.mainhand with minecraft:ominous_trial_key 2");
        c.runOnClient(mc -> VisionVault.configure(true,EnumSet.of(VaultReward.WIND_BURST)));
        place(world,true,"visionmod:test_flow","visionmod:test_flow");
        awaitDisplay(c,VaultReward.FLOW_BANNER);
        c.getInput().pressMouse(1);
        c.waitTicks(6);
        var tape = c.computeOnClient(mc -> TapeMouse.settings());
        try {
            c.runOnClient(mc -> {
                mc.mouseHandler.grabMouse();
                TapeMouse.restore(new TapeInterval(true,50,0));
                TapeMouse.toggle();
            });
            c.waitTicks(24);
            world.getServer().runOnServer(server -> check(server.getPlayerList().getPlayers().getFirst()
                .getMainHandItem().getCount()==2, "Banner or right click bypassed the Wind Burst filter"));
            // Positive control: the same input should open it as soon as the guard is disabled.
            c.runOnClient(mc -> VisionVault.toggle());
            c.waitFor(mc -> mc.player.getMainHandItem().getCount()==1,60);
        } finally {
            c.runOnClient(mc -> TapeMouse.restore(tape));
        }

        // Even though the server will award a banner, the activation must report a book.
        world.getServer().runCommand("item replace entity @p weapon.mainhand with minecraft:ominous_trial_key 2");
        place(world,true,"visionmod:test_wind","visionmod:test_flow");
        awaitDisplay(c,VaultReward.WIND_BURST);
        c.runOnClient(mc -> {
            mc.gui.getChat().clearMessages(false);
            mc.getToastManager().clear();
            VisionVault.toggle();
        });
        c.waitFor(mc -> mc.player.getMainHandItem().getCount()==1
            && mc.level.getBlockEntity(POS) instanceof VaultBlockEntity vault
            && vault.getSharedData().getDisplayItem().is(Items.FLOW_BANNER_PATTERN),80);
        c.runOnClient(mc -> {
            var message = (Component)GuiTestInput.field(mc.gui,"overlayMessageString");
            check(message != null && message.getString().equals("Автоключ · "+VaultReward.WIND_BURST.label()),
                "Activation was attributed to the payout instead of the display: "+message);
        });
        VisualWorldGameTest.capture(c,"156-vault-trigger");
        c.waitTicks(22);
        world.getServer().runOnServer(server -> check(server.getPlayerList().getPlayers().getFirst()
            .getMainHandItem().getCount()==1,"Expected exactly one key on the book display"));
    }
}
