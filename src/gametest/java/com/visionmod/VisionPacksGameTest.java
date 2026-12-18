package com.visionmod;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.resources.Identifier;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import static com.visionmod.GuiTestInput.*;
import static com.visionmod.VisionPacks.*;
import static com.visionmod.VisionPacks.Slot.*;

final class VisionPacksGameTest {
    private static void snap(ClientGameTestContext c,String name)throws IOException{
        move(c,2,2);c.waitTicks(2);VisualWorldGameTest.capture(c,name);
    }
    private static void tap(ClientGameTestContext c,int x,int y){
        click(c,x,y,0);c.waitTicks(2);
    }
    private static void pick(ClientGameTestContext c,VisionPacksScreen s,int n){
        tap(c,s.cardX(n)+10,s.cardY(n)+10);
    }
    private static void apply(ClientGameTestContext c,VisionPacksScreen s){
        tap(c,s.x+s.w-61,s.y+s.h-20);
        c.waitFor(mc->mc.getOverlay()==null,600);
        c.waitTicks(5);
        check(error.isEmpty()&&read().equals(current),"Pack persistence or load failure: "+error);
    }
    private static byte[] image(Minecraft mc,Slot slot){
        return image(mc,slot.files.getFirst());
    }
    private static byte[] image(Minecraft mc,Identifier id){
        try(var in=mc.getResourceManager().getResource(id).orElseThrow().open()){return in.readAllBytes();}
        catch(IOException e){throw new AssertionError(e);}
    }
    private static void migration(){
        var old=new Properties();
        old.setProperty("base","Ember");
        old.setProperty("MACE","Jade");
        for(String key:List.of("DIRT","PLANKS","LOGS","STONE","GRASS","COBBLE","BRICKS","SAND"))old.setProperty(key,"Solar");
        check(fromProperties(old).forSlot(BLOCKS).equals("Solar"),"Matching legacy blocks");
        old.setProperty("STONE","Abyss");
        check(fromProperties(old).forSlot(BLOCKS).equals("Ember")&&fromProperties(old).forSlot(MACE).equals("Jade"),"Mixed legacy blocks");
        old.setProperty("BLOCKS","Glacier");
        check(fromProperties(old).forSlot(BLOCKS).equals("Glacier"),"Explicit block choice must win");
    }
    private static String maceSprite(ItemStackRenderState state){
        check(!state.isEmpty(),"Empty mace");
        var sprite=state.pickParticleIcon(net.minecraft.util.RandomSource.create(123));
        check(sprite!=null,"Missing mace sprite");
        return sprite.contents().name().getPath();
    }
    private static void gear(ClientGameTestContext c,VisionPacksScreen s,TestSingleplayerContext world,boolean live)throws Exception{
        var before=current;
        c.getInput().resizeWindow(1440,900);
        c.waitTicks(4);
        if(live){
            tap(c,s.sourceX(0)+7,s.y+19);
            tap(c,s.tabX(1)+8,s.bar+7);
            tap(c,s.slotX(1)+8,s.sub+7);
            pick(c,s,0);
            snap(c,"87-gear-pvp-mace");
        }
        tap(c,s.sourceX(1)+7,s.y+19);
        tap(c,s.tabX(4)+8,s.bar+7);
        pick(c,s,0);
        snap(c,"87-gear-inventory");
        tap(c,s.tabX(5)+8,s.bar+7);
        pick(c,s,6);
        snap(c,"88-gear-armor");
        apply(c,s);
        var expected=before.select(INVENTORY,"Aurora").select(ARMOR,"Glacier");
        if(live)expected=expected.select(MACE,PackLibrary.catalog().get(2).id());
        check(current.equals(expected),"Mixed gear "+current);
        c.runOnClient(mc->{
            for(var slot:List.of(INVENTORY,ARMOR)){
                builtin(current.forSlot(slot)).forEach((id,data)->{
                    if(PackSections.accepts(slot,id))check(Arrays.equals(image(mc,id),data),"Wrong "+slot+" "+id);
                });
            }
            if(live){
                for(String path:List.of("models/item/mace_in_hand.json","textures/item/mace_in_hand.png"))
                    check(mc.getResourceManager().getResource(Identifier.withDefaultNamespace(path)).orElseThrow()
                        .sourcePackId().equals("visionmod:mix"),"Missing held asset "+path);
            }
            for(var context:List.of(ItemDisplayContext.GUI, ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,
                    ItemDisplayContext.FIRST_PERSON_LEFT_HAND, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
                    ItemDisplayContext.THIRD_PERSON_LEFT_HAND)){
                var state=new ItemStackRenderState();
                mc.getItemModelResolver().updateForLiving(state,new ItemStack(Items.MACE),context,mc.player);
                var box=state.getModelBoundingBox();
                System.out.println("[VisionMod][MACE] "+context+" "+box);
                boolean gui=context==ItemDisplayContext.GUI;
                var sprite=maceSprite(state);
                check(sprite.equals(gui?"item/mace":live?"item/mace_in_hand":"item/vision_mace"),"Wrong "+context+" sprite "+sprite);
                // Display transforms include rotation, so a held item's depth may approach its length.
                check(gui?box.getZsize()<0.1:box.getZsize()>0.18,"Missing mace geometry "+context);
            }
        });
        c.setScreen(()->null);
        for(String item:List.of("armor.head diamond_helmet","armor.chest diamond_chestplate",
                "armor.legs diamond_leggings","armor.feet diamond_boots","hotbar.2 netherite_helmet",
                "hotbar.3 netherite_chestplate","hotbar.4 netherite_leggings","hotbar.5 netherite_boots",
                "hotbar.6 ender_pearl","hotbar.7 wind_charge","hotbar.8 golden_apple")){
            world.getServer().runCommand("item replace entity @p "+item.replace(" "," with minecraft:"));
        }
        world.getServer().runCommand("gamemode survival @p");
        c.waitFor(mc->!mc.player.isCreative(),160);
        c.runOnClient(mc->{mc.gui.getChat().clearMessages(false);mc.getToastManager().clear();});
        world.getClientWorld().waitForChunksRender();
        c.waitTicks(18);
        snap(c,"89-gear-mace");
        c.setScreen(()->new InventoryScreen(Minecraft.getInstance().player));
        snap(c,"90-gear-worn");
        c.setScreen(()->null);
        world.getServer().runCommand("tp @p 0 -60 24 0 0");
        c.runOnClient(mc->mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        c.waitTicks(10);
        snap(c,"91-gear-front");
        if(live){
            c.setScreen(()->s);c.waitTicks(4);
            tap(c,s.tabX(1)+8,s.bar+7);
            tap(c,s.slotX(1)+8,s.sub+7);
            pick(c,s,6);
            snap(c,"91-vision-maces");
            tap(c,s.tabX(5)+8,s.bar+7);
            apply(c,s);
            check(current.equals(expected.select(MACE,"Glacier")),"Replace downloaded mace only");
            c.setScreen(()->null);c.waitTicks(12);
            snap(c,"91-vision-front");
        }
        c.runOnClient(mc->mc.options.setCameraType(CameraType.FIRST_PERSON));
        if(live){
            c.waitTicks(10);
            snap(c,"91-vision-hand");
        }
        world.getServer().runCommand("gamemode creative @p");
        c.setScreen(()->s);c.waitTicks(4);
        tap(c,s.sourceX(live?0:2)+7,s.y+19);
        pick(c,s,1);
        snap(c,"92-gear-other-armor");
        tap(c,s.tabX(4)+8,s.bar+7);
        pick(c,s,1);
        snap(c,"93-gear-other-inventory");
        apply(c,s);
        c.runOnClient(mc->{
            for(var slot:List.of(INVENTORY,ARMOR)){
                for(var id:slot.files.subList(0,slot==ARMOR?2:1)){
                    var src=mc.getResourceManager().getResource(id).orElseThrow().sourcePackId();
                    check(src.equals(slot==ARMOR?"visionmod:armor":"visionmod:inventory"),"Wrong "+id+" from "+src);
                }
            }
        });
        var mixed=current;
        tap(c,s.x+110,s.y+s.h-20);
        apply(c,s);
        check(current.equals(mixed.select(INVENTORY,"")),"Restore inventory only");
    }
    private static void localMaces(ClientGameTestContext c,VisionPacksScreen s)throws IOException{
        var dir=c.computeOnClient(Minecraft::getResourcePackDirectory);
        var style=builtin("Jade");
        for(String name:List.of("z-flat","z-held")){
            var pack=Files.createDirectory(dir.resolve(name));
            Files.writeString(pack.resolve("pack.mcmeta"),
                "{\"pack\":{\"description\":\"Test\",\"min_format\":75,\"max_format\":75}}");
            // No pack.png. The model-only pack also has no GUI mace sprite.
            for(String file:name.equals("z-flat")?List.of("textures/item/mace.png"):
                    List.of("items/mace.json","models/item/vision_mace.json","textures/item/vision_mace.png")){
                var out=pack.resolve("assets/minecraft/"+file);
                Files.createDirectories(out.getParent());
                Files.write(out,style.get(Identifier.withDefaultNamespace(file)));
            }
        }
        tap(c,s.x+s.w-35,s.sub+7);
        tap(c,s.tabX(1)+8,s.bar+7);
        tap(c,s.slotX(1)+8,s.sub+7);
        var before=current;
        for(int i:List.of(2,3)){
            pick(c,s,i);
            apply(c,s);
            check(current.equals(before.select(MACE,i==2?"file/z-flat":"file/z-held")),"Local mace "+current);
            c.runOnClient(mc->{
                var state=new ItemStackRenderState();
                mc.getItemModelResolver().updateForLiving(state,new ItemStack(Items.MACE),ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,mc.player);
                var sprite=maceSprite(state);
                check(sprite.equals(i==2?"item/mace":"item/visionmod_mace/item/vision_mace"),"Old geometry or missing model "+sprite);
                if(i==2)check(Arrays.equals(image(mc,MACE),style.get(MACE.files.getFirst())),"Flat icon missing");
            });
        }
    }
    static void run(ClientGameTestContext c,TestSingleplayerContext world)throws Exception{
        migration();
        boolean live="1".equals(System.getenv("VISIONMOD_PACK_LIVE"));
        check(current.equals(EMPTY),"Unexpected packs at start");
        var packs=PackLibrary.catalog();
        check(packs.size()==10&&STYLES.size()==10,"Catalog size");
        for(String name:STYLES)for(var type:Slot.values())for(var id:type.files)
            check(builtin(name).containsKey(id),name+" lacks "+id);
        int scale=c.computeOnClient(mc->mc.options.guiScale().get());
        c.runOnClient(mc->mc.options.guiScale().set(2));
        var stone=Identifier.withDefaultNamespace("textures/block/stone.png");
        var original=c.computeOnClient(mc->image(mc,stone));
        var selected=c.computeOnClient(mc->List.copyOf(mc.getResourcePackRepository().getSelectedIds()));
        c.getInput().resizeWindow(1440,900);
        c.setScreen(VisionDashboardScreen::new);c.waitTicks(5);
        int[] button=c.computeOnClient(mc->{
            var l=DashboardLayout.of(mc.screen.width,mc.screen.height);
            return new int[]{(mc.screen.width-l.width())/2+l.packsLeft()+5,(mc.screen.height-l.height())/2+l.navigationTop()+7};
        });
        snap(c,"78-pack-button");
        tap(c,button[0],button[1]);
        var s=c.computeOnClient(mc->(VisionPacksScreen)mc.screen);
        snap(c,"79-pvp");
        if(live){
            // A single click on the model-only pack must download and select
            // it, without a prior bulk download or a second click.
            tap(c,s.tabX(1)+8,s.bar+7);
            tap(c,s.slotX(1)+8,s.sub+7);
            pick(c,s,0);
            c.waitFor(mc->mc.getResourcePackRepository().isAvailable(packs.get(2).id()),1000);
            c.waitTicks(4);
            apply(c,s);
            check(current.equals(EMPTY.select(MACE,packs.get(2).id())),"One-click 3D download");
            c.runOnClient(mc->{
                var state=new ItemStackRenderState();
                mc.getItemModelResolver().updateForLiving(state,new ItemStack(Items.MACE),ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,mc.player);
                check(maceSprite(state).equals("item/mace_in_hand"),"Standalone 3D mace");
            });
            tap(c,s.x+30,s.y+s.h-20);
            apply(c,s);
            tap(c,s.tabX(0)+7,s.bar+7);
            tap(c,s.x+s.w-35,s.sub+7);
            c.waitFor(mc->packs.stream().allMatch(p->mc.getResourcePackRepository().isAvailable(p.id())),1400);
            c.runOnClient(mc->{
                for(var p:packs)check(mc.getResourcePackRepository().getPack(p.id()).getCompatibility().isCompatible(),p.name());
            });
            snap(c,"80-installed");
            pick(c,s,0);
            tap(c,s.tabX(1)+8,s.bar+7);
            snap(c,"81-pvp-swords");
            pick(c,s,1);
            tap(c,s.slotX(1)+8,s.sub+7);
            pick(c,s,1);
            snap(c,"82-maces");
        }else{
            // A real ZIP opened via the vanilla pack repository, in the isolated test instance.
            var path=c.computeOnClient(mc->mc.getResourcePackDirectory().resolve("test-ember.zip"));
            try(var in=VisionPacks.class.getResourceAsStream("/visionmod/packs/Ember.zip")){Files.copy(in,path);}
            try(var in=VisionPacks.class.getResourceAsStream("/visionmod/packs/Glacier.zip")){
                Files.copy(in,path.resolveSibling("test-glacier.zip"));
            }
            tap(c,s.sourceX(2)+7,s.y+19);
            tap(c,s.x+s.w-35,s.sub+7);
            pick(c,s,0);
            tap(c,s.sourceX(1)+7,s.y+19);
            tap(c,s.tabX(1)+8,s.bar+7);
            pick(c,s,4);
            tap(c,s.slotX(1)+8,s.sub+7);
            pick(c,s,1);
        }
        tap(c,s.sourceX(1)+7,s.y+19);
        tap(c,s.tabX(2)+8,s.bar+7);
        check(s.slot==BLOCKS,"Block tab");
        tap(c,s.cardX(6)+s.cw/3,s.cardY(6)+s.ch/3);
        tap(c,s.cardX(7)+2*s.cw/3,s.cardY(7)+2*s.ch/3);
        snap(c,"83-pack-blocks");
        check(current.equals(EMPTY),"Choice leaked before apply");
        apply(c,s);
        check(current.base().equals(live?packs.get(0).id():"file/test-ember.zip")&&current.overrides().size()==3&&current.forSlot(BLOCKS).equals("Amethyst"),
            "Mixed pack state "+current);
        c.runOnClient(mc->{
            builtin("Amethyst").forEach((id,data)->{
                if(isBlockTexture(id))check(Arrays.equals(image(mc,id),data),"Wrong block "+id);
            });
            check(selected.equals(List.copyOf(mc.getResourcePackRepository().getSelectedIds())),"Modified vanilla list");
            if(live){
                check(mc.getResourceManager().getResource(Identifier.withDefaultNamespace("models/item/mace_spike.json")).isPresent(),"Missing 3D mace");
                check(current.forSlot(SWORD).equals(packs.get(1).id()),"PvP swords");
            }else{
                check(Arrays.equals(image(mc,PEARL),builtin("Ember").get(PEARL.files.getFirst())),"Whole ZIP missing");
                check(Arrays.equals(image(mc,SWORD),builtin("Jade").get(SWORD.files.getFirst())),"Mixed sword missing");
                check(Arrays.equals(image(mc,MACE),builtin("Sakura").get(MACE.files.getFirst())),"Mixed mace missing");
            }
        });
        c.getInput().resizeWindow(640,480);c.waitTicks(3);
        snap(c,"84-pack-compact");
        check(s.page==1,"Resized grid should keep the selected set visible");
        tap(c,s.x+s.w-144,s.y+s.h-18);
        check(s.page==0,"Manual pagination on the block tab");
        c.setScreen(()->null);
        world.getServer().runCommand("tp @p 0 -60 24 0 15");
        c.waitFor(mc->mc.player.getZ()>23&&mc.level.hasChunkAt(new net.minecraft.core.BlockPos(0,-60,28)),180);
        world.getClientWorld().waitForChunksRender();
        world.getServer().runCommand("fill -3 -61 24 3 -61 31 minecraft:stone");
        world.getServer().runCommand("setblock 2 -60 28 minecraft:oak_log");
        world.getServer().runCommand("setblock 1 -60 28 minecraft:oak_planks");
        world.getServer().runCommand("setblock 0 -60 28 minecraft:dirt");
        world.getServer().runCommand("setblock -1 -60 28 minecraft:cobblestone");
        world.getServer().runCommand("setblock -2 -60 28 minecraft:stone");
        world.getServer().runCommand("item replace entity @p weapon.mainhand with minecraft:mace");
        world.getServer().runCommand("item replace entity @p hotbar.1 with minecraft:diamond_sword");
        c.getInput().resizeWindow(1280,720);
        c.waitFor(mc->mc.player.getMainHandItem().is(net.minecraft.world.item.Items.MACE)
            &&mc.level.getBlockState(new net.minecraft.core.BlockPos(0,-60,28)).is(net.minecraft.world.level.block.Blocks.DIRT),160);
        c.runOnClient(mc->{mc.gui.getChat().clearMessages(false);mc.getToastManager().clear();});
        world.getClientWorld().waitForChunksRender();
        c.waitTicks(36);
        snap(c,"85-pack-world");
        c.setScreen(()->s);c.waitTicks(3);
        var before=current;
        tap(c,s.sourceX(live?0:2)+10,s.y+19);
        var external=live?packs.getLast().id():"file/test-glacier.zip";
        pick(c,s,live?5:1);
        snap(c,"86-pack-external");
        apply(c,s);
        check(current.equals(before.select(BLOCKS,external)),"Block set changed other choices "+current);
        c.runOnClient(mc->{
            try(var pack=local(mc.getResourcePackRepository(),external).open()){
                var files=mc.getResourceManager().listResources("textures/block",VisionPacks::isBlockTexture);
                pack.listResources(net.minecraft.server.packs.PackType.CLIENT_RESOURCES,"minecraft","textures/block",(id,input)->{
                    if(!isBlockTexture(id)||!id.getPath().endsWith(".png"))return;
                    try(var in=input.get()){
                        check(files.containsKey(id)&&files.get(id).sourcePackId().equals("visionmod:blocks"),"Missing layer "+id);
                        check(Arrays.equals(image(mc,id),in.readAllBytes()),"Wrong local texture "+id);
                    }catch(IOException ex){throw new AssertionError(ex);}
                });
                check(mc.getResourceManager().getResource(SWORD.files.getFirst()).orElseThrow().sourcePackId().equals("visionmod:mix"),"Leaked item texture");
            }
        });
        tap(c,s.x+110,s.y+s.h-20);
        apply(c,s);
        check(current.equals(before.select(BLOCKS,"")),"Restore base blocks only");
        gear(c,s,world,live);
        if(!live)localMaces(c,s);
        if(live){
            tap(c,s.sourceX(0)+10,s.y+19);
            tap(c,s.tabX(0)+7,s.bar+7);
            for(int i=0;i<packs.size();i++){
                pick(c,s,i);
                apply(c,s);
                var p=packs.get(i);
                c.runOnClient(mc->{
                    check(current.base().equals(p.id())&&current.overrides().isEmpty(),"Apply full "+p.name());
                    check(mc.getResourceManager().listPacks().anyMatch(a->a.packId().equals(p.id())),"Missing pack "+p.name());
                    if(p.project().equals("pvp")){
                        for(var id:ARMOR.files)
                            check(mc.getResourceManager().getResource(id).orElseThrow().sourcePackId().equals("visionmod:mix"),
                                "Missing converted legacy armor "+id);
                    }
                    System.out.println("[VisionMod][PACK_LIVE] PASS "+p.name());
                });
            }
        }
        tap(c,s.x+30,s.y+s.h-20);
        apply(c,s);
        check(current.equals(EMPTY)&&Arrays.equals(original,c.computeOnClient(mc->image(mc,stone))),"Reset");
        c.setScreen(()->null);
        world.getServer().runCommand("clear @p");
        world.getServer().runCommand("fill -2 -60 28 2 -60 28 minecraft:air");
        world.getServer().runCommand("fill -3 -61 24 3 -61 31 minecraft:grass_block");
        c.runOnClient(mc->mc.options.guiScale().set(scale));
        world.getServer().runCommand("tp @p 0 -59 0 0 0");
        c.waitTicks(3);
        System.out.println("[VisionMod][PACKS] PASS: catalog, whole ZIP, blocks, inventory, armor, held mace, migration, reload, reset, compact GUI, live="+live);
    }
}
