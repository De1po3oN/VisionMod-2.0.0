package com.visionmod;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.TooltipDisplay;

import static com.visionmod.GuiTestInput.*;

/** Follow a real slot hover through the deferred tooltip, including the final component order. */
final class VisionShulkerGameTest {
    private static ItemStack box() {
        var stack = new ItemStack(Items.PURPLE_SHULKER_BOX);
        var items = new ArrayList<ItemStack>();
        for (int i = 0; i < 27; i++) items.add(ItemStack.EMPTY);
        items.set(0, new ItemStack(Items.DIAMOND_SWORD));
        items.set(1, new ItemStack(Items.MACE));
        items.set(3, new ItemStack(Items.GOLDEN_APPLE, 24));
        items.set(4, new ItemStack(Items.ENDER_PEARL, 16));
        items.set(5, new ItemStack(Items.WIND_CHARGE, 64));
        items.set(7, new ItemStack(Items.TOTEM_OF_UNDYING));
        items.set(8, new ItemStack(Items.TOTEM_OF_UNDYING));
        items.set(9, new ItemStack(Items.NETHERITE_HELMET));
        items.set(10, new ItemStack(Items.NETHERITE_CHESTPLATE));
        items.set(11, new ItemStack(Items.NETHERITE_LEGGINGS));
        items.set(12, new ItemStack(Items.NETHERITE_BOOTS));
        items.set(16, new ItemStack(Items.OBSIDIAN, 64));
        items.set(17, new ItemStack(Items.END_CRYSTAL, 64));
        items.set(18, new ItemStack(Items.ELYTRA));
        items.set(19, new ItemStack(Items.FIREWORK_ROCKET, 56));
        items.set(26, new ItemStack(Items.EXPERIENCE_BOTTLE, 32));
        stack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Боевой набор"));
        stack.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("Запас на вторую дуэль"))));
        return stack;
    }

    private static final class Probe extends GuiGraphics {
        List<Component> text = List.of();
        List<ClientTooltipComponent> parts = List.of();
        int calls;
        Probe(Minecraft mc) { super(mc, new GuiRenderState(), 0, 0); }

        @Override public void setTooltipForNextFrame(Font f, List<Component> lines,
                Optional<TooltipComponent> image, int x, int y, Identifier style) {
            text = lines;
            super.setTooltipForNextFrame(f, lines, image, x, y, style);
        }

        @Override public void renderTooltip(Font f, List<ClientTooltipComponent> items, int x, int y,
                                            ClientTooltipPositioner positioner, Identifier style) {
            calls++;
            parts = items;
        }
    }

    private static Probe inspect(Minecraft mc) {
        try {
            var render = AbstractContainerScreen.class.getDeclaredMethod("renderTooltip", GuiGraphics.class, int.class, int.class);
            render.setAccessible(true);
            var probe = new Probe(mc);
            render.invoke(mc.screen, probe, 80, 80);
            probe.renderDeferredElements();
            check(probe.calls == 1, "Tooltip count " + probe.calls);
            return probe;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    static void run(ClientGameTestContext c, TestSingleplayerContext world) throws Exception {
        c.getInput().resizeWindow(1280,720);
        world.getServer().runCommand("gamemode survival @p");
        world.getServer().runOnServer(server -> {
            var inv = server.getPlayerList().getPlayers().getFirst().getInventory();
            inv.setItem(9, box());
            inv.setItem(8, box());
            inv.setItem(7, new ItemStack(Items.DIAMOND));
            inv.setItem(6, new ItemStack(Items.BLUE_SHULKER_BOX));
        });
        c.waitFor(mc -> mc.player.getInventory().getItem(9).is(Items.PURPLE_SHULKER_BOX), 60);
        c.runOnClient(mc -> {
            mc.options.guiScale().set(3);
            mc.options.advancedItemTooltips = false;
            mc.getToastManager().clear();
            mc.gui.getChat().clearMessages(false);
            VisionModClient.enabled = VisionAdvanced.shulkerGrid = true;
        });
        c.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
        c.waitTicks(4);
        slot(c,9);
        c.waitTicks(4);
        VisualWorldGameTest.capture(c,"147-shulker");
        c.runOnClient(mc -> {
            var p = inspect(mc);
            check(p.text.size() == 2 && p.text.getFirst().getString().contains("Боевой набор")
                && p.text.getLast().getString().contains("вторую дуэль"), "Name and lore only: " + p.text);
            check(p.parts.size() == 3 && p.parts.get(1) instanceof VisionShulkerGrid, "Expected name, grid, lore");
            var grid = p.parts.get(1);
            check(grid.getWidth(mc.font) == 162 && grid.getHeight(mc.font) >= 54, "Grid has no reserved space");
            var slots = (List<?>) field(grid, "slots");
            check(slots.size() == 27 && ((ItemStack)slots.get(2)).isEmpty()
                && ((ItemStack)slots.get(26)).getCount() == 32, "Grid compacted or truncated");
            var hidden = box();
            hidden.set(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT.withHidden(DataComponents.CONTAINER,true));
            check(VisionShulkerGrid.forStack(hidden) == null, "Revealed a hidden container");
            VisionAdvanced.shulkerGrid = false;
            var vanilla = inspect(mc);
            check(vanilla.text.size() == 8 && vanilla.parts.size() == 8, "Unexpected vanilla summary " + vanilla.text);
            VisionAdvanced.shulkerGrid = true;
            VisionModClient.enabled = false;
            check(inspect(mc).text.equals(vanilla.text), "Master toggle did not restore vanilla");
            VisionModClient.enabled = true;
        });
        slot(c,43);
        c.waitTicks(3);
        c.runOnClient(mc -> check(inspect(mc).parts.size() == 1, "Ordinary item changed"));
        slot(c,42);
        c.waitTicks(3);
        c.runOnClient(mc -> check(inspect(mc).parts.get(1) instanceof VisionShulkerGrid, "Empty box missing"));
        c.getInput().resizeWindow(1280,960);
        c.runOnClient(mc -> {
            mc.options.guiScale().set(4);
            mc.options.advancedItemTooltips = true;
        });
        c.waitTicks(4);
        slot(c,44);
        c.waitTicks(4);
        VisualWorldGameTest.capture(c,"148-edge");
        c.runOnClient(mc -> {
            var advanced = inspect(mc);
            check(advanced.parts.get(1) instanceof VisionShulkerGrid && advanced.text.size() > 2,
                "F3+H info lost");
            var vanilla = Screen.getTooltipFromItem(mc, mc.player.getInventory().getItem(8));
            check(vanilla.size() == advanced.text.size() + 6
                && vanilla.subList(7, vanilla.size()).equals(advanced.text.subList(1, advanced.text.size())),
                "Advanced details changed or suppression leaked outside the hovered slot");
            mc.options.advancedItemTooltips = false;
        });
        c.setScreen(() -> null);
        chest(c, world);
        System.out.println("[VisionMod][SHULKER] PASS: inventory and chest, one tooltip, wrapped lines, title, grid, lore, gaps, count, F3+H, empty, hidden, ordinary and both toggles");
    }

    private static void chest(ClientGameTestContext c, TestSingleplayerContext world) throws Exception {
        c.getInput().resizeWindow(1280,720);
        c.runOnClient(mc -> {
            mc.options.guiScale().set(3);
            // A tooltip formatter can turn even the vanilla summary into nested components.
            ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
                if (!stack.is(Items.PURPLE_SHULKER_BOX) || !"Боевой набор".equals(stack.getHoverName().getString())) return;
                lines.replaceAll(line -> Component.empty().withStyle(ChatFormatting.GRAY).append(line));
                lines.add(Component.literal("Из хранилища").withStyle(ChatFormatting.DARK_AQUA));
            });
        });
        world.getServer().runCommand("tp @p 0 -60 0");
        world.getServer().runCommand("setblock 2 -60 0 minecraft:chest");
        world.getServer().runOnServer(server -> {
            var chest = (Container)server.overworld().getBlockEntity(new BlockPos(2,-60,0));
            chest.setItem(0, box());
            var hidden = box();
            hidden.set(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT.withHidden(DataComponents.CONTAINER, true));
            chest.setItem(1, hidden);
            server.getPlayerList().getPlayers().getFirst().openMenu((MenuProvider)chest);
        });
        c.waitFor(mc -> mc.screen instanceof ContainerScreen screen
            && screen.getMenu().getSlot(0).getItem().is(Items.PURPLE_SHULKER_BOX), 100);
        c.runOnClient(mc -> mc.gui.getChat().clearMessages(false));
        slot(c,0);
        c.waitTicks(4);
        VisualWorldGameTest.capture(c,"155-shulker-chest");
        c.runOnClient(mc -> {
            var p = inspect(mc);
            check(p.text.stream().map(Component::getString).toList().equals(
                List.of("Боевой набор", "Запас на вторую дуэль", "Из хранилища")), "Wrapped tooltip: " + p.text);
            check(p.parts.size() == 4 && p.parts.get(1) instanceof VisionShulkerGrid, "Missing chest grid");
            VisionAdvanced.shulkerGrid = false;
            var vanilla = inspect(mc);
            check(vanilla.text.size() == 9 && vanilla.parts.size() == 9, "Wrapped vanilla list lost");
            VisionAdvanced.shulkerGrid = true;
        });
        slot(c,1);
        c.waitTicks(3);
        c.runOnClient(mc -> {
            var p = inspect(mc);
            check(p.text.size() == 3 && p.parts.size() == 3, "Hidden chest contents revealed");
            mc.player.closeContainer();
        });
    }
}
