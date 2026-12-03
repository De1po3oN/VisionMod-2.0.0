package com.visionmod;

import java.util.EnumSet;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.VaultBlock;
import net.minecraft.world.level.block.entity.vault.VaultBlockEntity;
import net.minecraft.world.level.block.entity.vault.VaultState;
import net.minecraft.world.phys.BlockHitResult;

import static com.visionmod.GuiTestInput.check;

/** Different deterministic display and payout tables exercise a real key use on the server. */
final class VisionVaultGameTest {
    private static final BlockPos POS = new BlockPos(20,-59,21);
    private static final String CONFIG = "{config:{loot_table:'minecraft:blocks/diamond_block',"
        + "override_loot_table_to_display:'minecraft:blocks/heavy_core',key_item:{id:'minecraft:ominous_trial_key',count:1}}}";

    private static void place(TestSingleplayerContext world, boolean ominous) {
        world.getServer().runCommand("setblock 20 -59 21 air");
        world.getServer().runCommand("setblock 20 -59 21 minecraft:vault[ominous="+ominous+"]"+CONFIG);
    }

    private static void awaitDisplay(ClientGameTestContext context) {
        context.waitFor(mc -> mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(POS)
            && mc.level.getBlockEntity(POS) instanceof VaultBlockEntity vault
            && vault.getBlockState().getValue(VaultBlock.STATE)==VaultState.ACTIVE
            && vault.getSharedData().getDisplayItem().is(Items.HEAVY_CORE), 200);
    }

    static void run(ClientGameTestContext context, TestSingleplayerContext world) throws Exception {
        boolean enabled = VisionVault.enabled();
        var original = VisionVault.parse(VisionVault.selection());
        try {
            context.runOnClient(mc -> {
                VisionVault.configure(false,EnumSet.noneOf(VaultReward.class));
                mc.setWindowActive(true);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            });
            context.setScreen(VisionVaultScreen::new);
            context.waitTicks(2);
            PanelLayout layout = context.computeOnClient(mc -> PanelLayout.of(mc.screen.width,mc.screen.height));
            GuiTestInput.click(context,layout.x()+40,layout.bodyTop()+42,0);
            VisualWorldGameTest.capture(context,"44-ominous-vault-rewards");
            context.runOnClient(mc -> {
                check(VisionVault.selected(VaultReward.HEAVY_CORE), "Reward card did not toggle independently");
                check(VaultReward.values().length==25 && !VaultReward.WIND_BURST.matches(new ItemStack(Items.ENCHANTED_BOOK)),
                    "Missing reward choices or a book matched without its enchantment");
            });
            context.setScreen(() -> null);
            world.getServer().runCommand("gamemode survival @p");
            world.getServer().runCommand("tp @p 20.5 -60 18.5 0 0");
            world.getServer().runCommand("item replace entity @p weapon.mainhand with minecraft:stick");
            world.getServer().runCommand("item replace entity @p weapon.offhand with minecraft:ominous_trial_key 2");
            context.runOnClient(mc -> VisionVault.toggle());
            place(world,false);
            awaitDisplay(context);
            context.waitTicks(12);
            check(context.computeOnClient(mc -> mc.player.getOffhandItem().getCount()==2),"Normal vault consumed a key");
            context.runOnClient(mc -> VisionVault.configure(true,EnumSet.of(VaultReward.DIAMOND_BLOCK)));
            place(world,true);
            awaitDisplay(context);
            context.waitTicks(14);
            check(context.computeOnClient(mc -> mc.player.getOffhandItem().getCount()==2),"Mismatching display consumed a key");
            context.runOnClient(mc -> VisionVault.toggle(VaultReward.HEAVY_CORE));
            context.waitFor(mc -> mc.player.getOffhandItem().getCount()==1,80);
            context.waitTicks(22);
            world.getServer().runOnServer(server -> check(server.getPlayerList().getPlayers().getFirst()
                .getOffhandItem().getCount()==1,"Server did not process exactly one key"));
            System.out.println("[VisionMod][OMINOUS_VAULT] PASS: reward cards, ordinary vault and mismatch ignored, real server accepted one off-hand key on a display match");
        } finally {
            context.runOnClient(mc -> VisionVault.configure(enabled,original));
            context.setScreen(() -> null);
            world.getServer().runCommand("setblock 20 -59 21 air");
        }
    }
}
