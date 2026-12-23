package com.visionmod;

import java.util.List;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.rendering.v1.TooltipComponentCallback;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.ShulkerBoxBlock;

/** An item image inside the inventory tooltip. Minecraft measures and places it with the text. */
public final class VisionShulkerGrid implements TooltipComponent, ClientTooltipComponent {
    private static final int COLUMNS = 9, ROWS = 3, CELL = 18;
    private static final ThreadLocal<DataComponentGetter> PREVIEW = new ThreadLocal<>();
    private final NonNullList<ItemStack> slots = NonNullList.withSize(COLUMNS * ROWS, ItemStack.EMPTY);

    public static void init() {
        TooltipComponentCallback.EVENT.register(data -> data instanceof VisionShulkerGrid grid ? grid : null);
    }

    private VisionShulkerGrid(ItemContainerContents contents) {
        contents.copyInto(slots); // Preserve gaps and the last slot of a partially filled box.
    }

    public static VisionShulkerGrid forStack(ItemStack stack) {
        if (!VisionModClient.enabled || !VisionAdvanced.shulkerGrid
                || !(stack.getItem() instanceof BlockItem block)
                || !(block.getBlock() instanceof ShulkerBoxBlock)
                || stack.has(DataComponents.CONTAINER_LOOT)) return null;
        var display = stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT);
        if (display.hideTooltip() || !display.shows(DataComponents.CONTAINER)) return null;
        return new VisionShulkerGrid(stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY));
    }

    // ItemStack passes its component map to each tooltip provider. Scope the exclusion to
    // this particular hover so other stacks and ordinary tooltip queries remain untouched.
    public static List<Component> withoutSummary(ItemStack stack, Supplier<List<Component>> tooltip) {
        var previous = PREVIEW.get();
        PREVIEW.set(stack.getComponents());
        try {
            return tooltip.get();
        } finally {
            if (previous == null) PREVIEW.remove();
            else PREVIEW.set(previous);
        }
    }

    public static boolean replacesSummary(DataComponentGetter components) {
        return components != null && components == PREVIEW.get();
    }

    @Override public int getWidth(Font font) { return COLUMNS * CELL; }
    @Override public int getHeight(Font font) { return ROWS * CELL + 2; }

    @Override
    public void renderImage(Font font, int x, int y, int width, int height, GuiGraphics graphics) {
        int left = x + (width - getWidth(font)) / 2;
        for (int i = 0; i < slots.size(); i++) {
            int sx = left + (i % COLUMNS) * CELL, sy = y + 1 + (i / COLUMNS) * CELL;
            var item = slots.get(i);
            graphics.fill(sx, sy, sx + 17, sy + 17, item.isEmpty() ? 0x7C33324A : 0xD73B405A);
            graphics.fill(sx, sy, sx + 17, sy + 1, 0x23D1D8FF);
            if (!item.isEmpty()) {
                graphics.renderItem(item, sx, sy);
                graphics.renderItemDecorations(font, item, sx, sy);
            }
        }
    }
}
