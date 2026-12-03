package com.visionmod;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

/** Vanilla 1.21.11 reward_ominous_common, reward_ominous_rare and reward_ominous_unique. */
enum VaultReward {
    HEAVY_CORE(Items.HEAVY_CORE),
    ENCHANTED_GOLDEN_APPLE(Items.ENCHANTED_GOLDEN_APPLE),
    FLOW_TRIM(Items.FLOW_ARMOR_TRIM_SMITHING_TEMPLATE),
    FLOW_BANNER(Items.FLOW_BANNER_PATTERN),
    CREATOR(Items.MUSIC_DISC_CREATOR),
    DIAMOND_BLOCK(Items.DIAMOND_BLOCK),
    WIND_BURST(Enchantments.WIND_BURST), BREACH(Enchantments.BREACH), DENSITY(Enchantments.DENSITY),
    KNOCKBACK(Enchantments.KNOCKBACK), PUNCH(Enchantments.PUNCH), SMITE(Enchantments.SMITE),
    LOOTING(Enchantments.LOOTING), MULTISHOT(Enchantments.MULTISHOT),
    DIAMOND_AXE(Items.DIAMOND_AXE), DIAMOND_CHESTPLATE(Items.DIAMOND_CHESTPLATE),
    CROSSBOW(Items.CROSSBOW), GOLDEN_APPLE(Items.GOLDEN_APPLE), EMERALD_BLOCK(Items.EMERALD_BLOCK),
    IRON_BLOCK(Items.IRON_BLOCK), DIAMOND(Items.DIAMOND), EMERALD(Items.EMERALD),
    WIND_CHARGE(Items.WIND_CHARGE), SLOWNESS_ARROW(Items.TIPPED_ARROW), OMINOUS_BOTTLE(Items.OMINOUS_BOTTLE);

    private final Item item;
    private final ResourceKey<Enchantment> enchantment;
    private final ItemStack icon;

    VaultReward(Item item) {
        this.item = item;
        this.enchantment = null;
        this.icon = item == Items.TIPPED_ARROW
            ? PotionContents.createItemStack(item, Potions.STRONG_SLOWNESS) : new ItemStack(item);
        if (item == Items.DIAMOND_AXE || item == Items.DIAMOND_CHESTPLATE || item == Items.CROSSBOW) {
            icon.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        }
    }

    VaultReward(ResourceKey<Enchantment> enchantment) {
        this.item = Items.ENCHANTED_BOOK;
        this.enchantment = enchantment;
        this.icon = new ItemStack(item);
    }

    ItemStack icon() { return icon; }

    String label() {
        if (enchantment != null) return Component.translatable(enchantment.identifier().toLanguageKey("enchantment")).getString();
        return switch (this) {
            case CREATOR -> Component.translatable("jukebox_song.minecraft.creator").getString();
            case FLOW_TRIM -> Component.translatable("trim_pattern.minecraft.flow").getString();
            case FLOW_BANNER -> Component.translatable("item.minecraft.flow_banner_pattern.new").getString();
            default -> icon.getHoverName().getString();
        };
    }

    boolean matches(ItemStack display) {
        if (!display.is(item)) return false;
        if (enchantment != null) {
            var stored = display.get(DataComponents.STORED_ENCHANTMENTS);
            return stored != null && stored.keySet().stream().anyMatch(entry -> entry.is(enchantment));
        }
        if (item == Items.TIPPED_ARROW) {
            var potion = display.get(DataComponents.POTION_CONTENTS);
            return potion != null && potion.is(Potions.STRONG_SLOWNESS);
        }
        return true;
    }
}
