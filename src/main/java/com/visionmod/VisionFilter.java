package com.visionmod;

import java.util.EnumSet;
import java.util.List;
import java.util.Properties;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.animal.golem.AbstractGolem;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.BlockHitResult;

import static com.visionmod.VisionFilter.Group.*;

/** Two independent selections. Only the rendering and right-click paths consult these. */
public enum VisionFilter {
    HITBOXES("hitboxes", List.of(PLAYERS, ANIMALS, MONSTERS, VILLAGERS, HELPERS, ITEMS, PROJECTILES, VEHICLES, CRYSTALS, OTHER),
        EnumSet.of(PLAYERS)),
    NO_INTERACT("noInteract", List.of(CHESTS, STORAGE, CRAFTING, FURNACES, STATIONS, MACHINES, SPECIAL, DOORS, SWITCHES, BEDS),
        EnumSet.of(CHESTS, STORAGE, CRAFTING, FURNACES, STATIONS, MACHINES, SPECIAL));

    enum Group {
        PLAYERS("Игроки","Включая себя в F5", Items.PLAYER_HEAD),
        ANIMALS("Животные","Звери, птицы, рыбы и летучие мыши", Items.WHEAT),
        MONSTERS("Монстры","Враждебные мобы и боссы", Items.ZOMBIE_HEAD),
        VILLAGERS("Жители","Жители и бродячие торговцы", Items.EMERALD),
        HELPERS("Помощники","Големы и тихони", Items.IRON_INGOT),
        ITEMS("Предметы","Выпавшие вещи и сферы опыта", Items.DIAMOND),
        PROJECTILES("Снаряды","Стрелы, жемчуг и другие снаряды", Items.ARROW),
        VEHICLES("Транспорт","Лодки, плоты и вагонетки", Items.MINECART),
        CRYSTALS("Кристаллы","Кристаллы Энда", Items.END_CRYSTAL),
        OTHER("Остальные","Стойки для брони, рамки и прочее", Items.ARMOR_STAND),
        CHESTS("Сундуки","Все виды, включая эндер-сундуки", Items.CHEST),
        STORAGE("Бочки и шалкеры","Бочки и все цвета шалкеровых ящиков", Items.SHULKER_BOX),
        CRAFTING("Верстаки","Обычные столы для крафта", Items.CRAFTING_TABLE),
        FURNACES("Печи и зелья","Все виды печей и зельеварки", Items.FURNACE),
        STATIONS("Станки","Наковальня, чары и рабочие столы", Items.ANVIL),
        MACHINES("Механизмы","Воронки, раздатчики и крафтеры", Items.HOPPER),
        SPECIAL("Маяки и кафедры","Маяки и чтение книг на кафедре", Items.BEACON),
        DOORS("Двери и люки","Двери, люки и калитки", Items.OAK_DOOR),
        SWITCHES("Кнопки и рычаги","Все виды кнопок и рычаги", Items.LEVER),
        BEDS("Кровати","Кровати всех цветов", Items.RED_BED);

        final String title, description;
        final Item icon;
        Group(String title,String description,Item icon){
            this.title=title;this.description=description;this.icon=icon;
        }
    }

    final String key;
    final List<Group> groups;
    final EnumSet<Group> selected;
    private final EnumSet<Group> defaults;
    boolean enabled;

    VisionFilter(String key,List<Group> groups,EnumSet<Group> defaults){
        this.key=key;this.groups=groups;this.defaults=defaults;selected=defaults.clone();
    }
    boolean enabled(){return enabled;}
    public boolean active(){return enabled && VisionModClient.enabled;}
    void toggle(){enabled=!enabled;VisionAdvanced.save();}
    void resetSelection(){selected.clear();selected.addAll(defaults);}
    String summary(){return "Выбрано "+selected.size()+" из "+groups.size();}
    void load(Properties config){
        enabled=Boolean.parseBoolean(config.getProperty(key,"false"));
        selected.clear();
        for(var group:groups)
            if(Boolean.parseBoolean(config.getProperty(key+"."+group.name(),String.valueOf(defaults.contains(group)))))
                selected.add(group);
    }
    void save(Properties config){
        config.setProperty(key,String.valueOf(enabled));
        for(var group:groups)config.setProperty(key+"."+group.name(),String.valueOf(selected.contains(group)));
    }

    static Group target(Entity entity){
        if(entity instanceof Player)return PLAYERS;
        if(entity instanceof AbstractVillager)return VILLAGERS;
        if(entity instanceof AbstractGolem || entity instanceof Allay)return HELPERS;
        if(entity instanceof ItemEntity || entity instanceof ExperienceOrb)return ITEMS;
        if(entity instanceof Projectile)return PROJECTILES;
        if(entity instanceof VehicleEntity)return VEHICLES;
        if(entity instanceof EndCrystal)return CRYSTALS;
        return switch(entity.getType().getCategory()){
            case MONSTER -> MONSTERS;
            case MISC -> entity instanceof Animal?ANIMALS:OTHER;
            default -> ANIMALS;
        };
    }

    public static boolean hideHitbox(Entity entity){
        return HITBOXES.active() && !HITBOXES.selected.contains(target(entity));
    }

    static Group block(Block block){
        if(block instanceof AbstractChestBlock<?>)return CHESTS;
        if(block instanceof BarrelBlock || block instanceof ShulkerBoxBlock)return STORAGE;
        if(block instanceof AbstractFurnaceBlock || block instanceof BrewingStandBlock)return FURNACES;
        if(block instanceof AnvilBlock || block instanceof SmithingTableBlock || block instanceof EnchantingTableBlock
            || block instanceof StonecutterBlock || block instanceof GrindstoneBlock || block instanceof CartographyTableBlock
            || block instanceof LoomBlock)return STATIONS;
        if(block instanceof CraftingTableBlock)return CRAFTING;
        if(block instanceof HopperBlock || block instanceof DispenserBlock || block instanceof CrafterBlock)return MACHINES;
        if(block instanceof BeaconBlock || block instanceof LecternBlock)return SPECIAL;
        if(block instanceof DoorBlock || block instanceof TrapDoorBlock || block instanceof FenceGateBlock)return DOORS;
        if(block instanceof ButtonBlock || block instanceof LeverBlock)return SWITCHES;
        if(block instanceof BedBlock)return BEDS;
        return null;
    }

    public static boolean skipBlock(Player player,BlockHitResult hit){
        if(!NO_INTERACT.active())return false;
        // Vanilla already skips the block when sneaking with an item. Keep placement intact.
        if(!player.isSpectator() && player.isSecondaryUseActive() &&
            (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()))return false;
        return NO_INTERACT.selected.contains(block(player.level().getBlockState(hit.getBlockPos()).getBlock()));
    }
}
