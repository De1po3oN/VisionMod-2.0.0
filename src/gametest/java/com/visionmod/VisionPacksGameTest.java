package com.visionmod;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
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
        System.out.println("[VisionMod][PACKS] PASS: catalog, whole ZIP, one block set, separate weapons, migration, reload, reset, compact GUI, live="+live);
    }
}
