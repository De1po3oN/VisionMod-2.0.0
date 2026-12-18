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
import java.io.ByteArrayOutputStream;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.imageio.ImageIO;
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
    private static final String BASE="file/base.zip", OTHER="file/other.zip", ALT="file/alt.zip", HELD="file/held";
    private static String catalog(String project){
        return PackLibrary.catalog().stream().filter(p->project.equals(p.project())).findFirst().orElseThrow().id();
    }
    private static int show(ClientGameTestContext c,VisionPacksScreen s,String key){
        int index=c.computeOnClient(mc->s.keys().indexOf(key));
        check(index>=0,"Missing card "+key+" in tab "+s.tab);
        int page=index/s.capacity();
        while(s.page!=page){
            int from=s.page;
            int step=Integer.compare(page,from);
            tap(c,s.x+s.w-(step>0?117:144),s.y+s.h-18);
            check(s.page==from+step,"Pagination for "+key);
        }
        return index%s.capacity();
    }
    private static void pick(ClientGameTestContext c,VisionPacksScreen s,String key){
        int n=show(c,s,key);
        tap(c,s.cardX(n)+10,s.cardY(n)+10);
    }
    private static void snapPages(ClientGameTestContext c,VisionPacksScreen s,String name)throws IOException{
        var keys=c.computeOnClient(mc->s.keys());
        for(int i=0;i<keys.size();i+=s.capacity()){
            show(c,s,keys.get(i));
            snap(c,i==0?name:name+"-p"+(s.page+1));
        }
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
        old.setProperty("MACE",OTHER);
        old.setProperty("ARMOR","Jade");
        check(fromProperties(old).equals(EMPTY.select(MACE,OTHER)),"Deleted styles should not displace local choices");
        old.setProperty("base",BASE);
        check(fromProperties(old).forSlot(ARMOR).equals(BASE),"Deleted armor falls back to base");
        for(String key:List.of("DIRT","PLANKS","LOGS","STONE","GRASS","COBBLE","BRICKS","SAND"))old.setProperty(key,OTHER);
        check(fromProperties(old).forSlot(BLOCKS).equals(OTHER),"Matching legacy blocks");
        old.setProperty("STONE",ALT);
        check(fromProperties(old).forSlot(BLOCKS).equals(BASE)&&fromProperties(old).forSlot(MACE).equals(OTHER),"Mixed legacy blocks");
        old.setProperty("BLOCKS",ALT);
        check(fromProperties(old).forSlot(BLOCKS).equals(ALT),"Explicit block choice must win");
    }

    // Tiny test-only resources in the isolated client's resourcepacks directory.
    private static byte[] png(int width,int height,int rgb)throws IOException{
        var img=new BufferedImage(width,height,BufferedImage.TYPE_INT_ARGB);
        for(int y=0;y<height;y++)for(int x=0;x<width;x++)img.setRGB(x,y,0xff000000|rgb);
        var out=new ByteArrayOutputStream();
        ImageIO.write(img,"png",out);
        return out.toByteArray();
    }
    private static final String META="""
        {"pack":{"description":"Test","min_format":75,"max_format":75}}
        """;
    private static void fixture(Path dir,String key,int rgb)throws IOException{
        try(var zip=new ZipOutputStream(Files.newOutputStream(dir.resolve(key.substring(5))))){
            zip.putNextEntry(new ZipEntry("pack.mcmeta"));
            zip.write(META.getBytes(StandardCharsets.UTF_8));
            var tile=png(16,16,rgb);
            for(var slot:List.of(BLOCKS,SWORD,MACE,PEARL,ARMOR,INVENTORY)){
                for(var id:slot.files){
                    zip.putNextEntry(new ZipEntry("assets/minecraft/"+id.getPath()));
                    zip.write(switch(slot){
                        case ARMOR -> png(64,32,rgb);
                        case INVENTORY -> id.getPath().endsWith("/hotbar.png")?png(182,22,rgb):png(256,256,rgb);
                        default -> tile;
                    });
                }
            }
        }
    }
    private static void fixtures(Path dir)throws IOException{
        fixture(dir,BASE,0x4389b0);
        fixture(dir,OTHER,0xfcae36);
        fixture(dir,ALT,0x8577ca);
        // This model-only folder has neither a pack icon, a GUI sprite nor an item selector.
        var held=Files.createDirectory(dir.resolve("held"));
        Files.writeString(held.resolve("pack.mcmeta"),META);
        var root=held.resolve("assets/minecraft");
        Files.createDirectories(root.resolve("models/item"));
        Files.createDirectories(root.resolve("textures/item"));
        Files.write(root.resolve("textures/item/fixture.png"),png(16,16,0xaa66ee));
        Files.writeString(root.resolve("models/item/mace_in_hand.json"),"""
            {"textures":{"0":"minecraft:item/fixture"},"elements":[
              {"from":[4,0,4],"to":[12,16,12],"faces":{
                "north":{"texture":"#0"},"south":{"texture":"#0"},"up":{"texture":"#0"},
                "west":{"texture":"#0"},"east":{"texture":"#0"},"down":{"texture":"#0"}}}]}
            """);
    }
    private static void verifySection(Minecraft mc,Slot slot){
        try(var section=new PackSections(local(mc.getResourcePackRepository(),current.forSlot(slot)).open(),slot)){
            var manager=mc.getResourceManager();
            for(var id:slot.files.subList(0,slot==ARMOR?2:1)){
                var src=manager.getResource(id).orElseThrow().sourcePackId();
                check(src.equals(slot==ARMOR?"visionmod:armor":"visionmod:inventory"),"Wrong "+id+" from "+src);
            }
            section.files.forEach((id,input)->{
                try(var in=input.get()){
                    check(Arrays.equals(image(mc,id),in.readAllBytes()),"Wrong "+slot+" "+id);
                }catch(IOException ex){throw new AssertionError(ex);}
            });
        }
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
        var inventory=live?catalog("default-dark-mode"):OTHER;
        var armor=live?catalog("spryzeens-knight-armor"):ALT;
        var mace=live?catalog("mace-but-3d-resourcepack"):HELD;
        tap(c,s.tabX(1)+8,s.bar+7);
        tap(c,s.slotX(1)+8,s.sub+7);
        pick(c,s,mace);
        snap(c,"87-gear-pvp-mace");
        tap(c,s.tabX(4)+8,s.bar+7);
        pick(c,s,inventory);
        snapPages(c,s,"87-gear-inventory");
        tap(c,s.tabX(5)+8,s.bar+7);
        pick(c,s,armor);
        snapPages(c,s,"88-gear-armor");
        apply(c,s);
        var expected=before.select(INVENTORY,inventory).select(ARMOR,armor).select(MACE,mace);
        check(current.equals(expected),"Mixed gear "+current);
        c.runOnClient(mc->{
            verifySection(mc,INVENTORY);
            verifySection(mc,ARMOR);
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
                check(sprite.equals(gui?"item/mace":live?"item/mace_in_hand":"item/visionmod_mace/item/fixture"),"Wrong "+context+" sprite "+sprite);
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
        c.runOnClient(mc->mc.options.setCameraType(CameraType.FIRST_PERSON));
        world.getServer().runCommand("gamemode creative @p");
        c.setScreen(()->s);c.waitTicks(4);
        var nextArmor=live?catalog("minimal-armor-countxd"):OTHER;
        var nextInventory=live?catalog("transparent-gui-and-hud"):ALT;
        pick(c,s,nextArmor);
        snap(c,"92-gear-other-armor");
        tap(c,s.tabX(4)+8,s.bar+7);
        pick(c,s,nextInventory);
        snap(c,"93-gear-other-inventory");
        apply(c,s);
        check(current.equals(expected.select(ARMOR,nextArmor).select(INVENTORY,nextInventory)),"Replaced other choices");
        c.runOnClient(mc->{
            verifySection(mc,ARMOR);
            verifySection(mc,INVENTORY);
        });
        var mixed=current;
        tap(c,s.x+110,s.y+s.h-20);
        apply(c,s);
        check(current.equals(mixed.select(INVENTORY,"")),"Restore inventory only");
    }
    private static void localMaces(ClientGameTestContext c,VisionPacksScreen s){
        tap(c,s.tabX(1)+8,s.bar+7);
        tap(c,s.slotX(1)+8,s.sub+7);
        var before=current;
        for(var key:List.of(OTHER,HELD)){
            pick(c,s,key);
            apply(c,s);
            check(current.equals(before.select(MACE,key)),"Local mace "+current);
            c.runOnClient(mc->{
                var state=new ItemStackRenderState();
                mc.getItemModelResolver().updateForLiving(state,new ItemStack(Items.MACE),ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,mc.player);
                var sprite=maceSprite(state);
                check(sprite.equals(key.equals(OTHER)?"item/mace":"item/visionmod_mace/item/fixture"),"Old geometry or missing model "+sprite);
                if(key.equals(OTHER))check(Arrays.equals(image(mc,MACE),image(mc,SWORD)),"Flat icon missing");
            });
        }
    }
    // Optionally replay a previous verified download offline in the isolated client.
    private static void cachedPacks(ClientGameTestContext c,VisionPacksScreen s,TestSingleplayerContext world,Path cache)throws Exception{
        var dir=c.computeOnClient(Minecraft::getResourcePackDirectory);
        for(var pack:PackLibrary.catalog()){
            try(var input=Files.newInputStream(cache.resolve(pack.filename()))){
                pack.install(input,dir);
            }
        }
        tap(c,s.tabX(0)+7,s.bar+7);
        tap(c,s.sourceX(1)+7,s.y+19);
        tap(c,s.x+s.w-35,s.sub+7);
        tap(c,s.sourceX(0)+7,s.y+19);
        tap(c,s.tabX(2)+8,s.bar+7);
        pick(c,s,catalog("sharpless-pvp"));
        snap(c,"94-blocks");
        tap(c,s.tabX(4)+8,s.bar+7);
        pick(c,s,catalog("default-dark-mode"));
        tap(c,s.tabX(5)+8,s.bar+7);
        pick(c,s,catalog("minimal-armor-countxd"));
        tap(c,s.tabX(1)+8,s.bar+7);
        tap(c,s.slotX(1)+8,s.sub+7);
        pick(c,s,catalog("amazing-mace-3d"));
        apply(c,s);
        check(current.base().isEmpty()&&current.overrides().size()==4,"Cached pack combination "+current);
        c.runOnClient(mc->{
            verifySection(mc,INVENTORY);
            verifySection(mc,ARMOR);
            var state=new ItemStackRenderState();
            mc.getItemModelResolver().updateForLiving(state,new ItemStack(Items.MACE),ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,mc.player);
            check(maceSprite(state).endsWith("/heavy_core"),"Missing Amazing Mace 3D texture "+maceSprite(state));
        });
        c.setScreen(()->null);
        world.getServer().runCommand("gamemode survival @p");
        c.waitFor(mc->!mc.player.isCreative(),160);
        c.runOnClient(mc->{mc.gui.getChat().clearMessages(false);mc.getToastManager().clear();});
        c.waitTicks(16);
        snap(c,"95-amazing-mace");
        c.setScreen(()->new InventoryScreen(Minecraft.getInstance().player));
        snap(c,"96-cached-inventory");
        world.getServer().runCommand("gamemode creative @p");
        c.setScreen(()->s);c.waitTicks(4);
        tap(c,s.x+30,s.y+s.h-20);
        apply(c,s);
        check(current.equals(EMPTY),"Reset cached packs");
    }
    static void run(ClientGameTestContext c,TestSingleplayerContext world)throws Exception{
        migration();
        boolean live="1".equals(System.getenv("VISIONMOD_PACK_LIVE"));
        check(current.equals(EMPTY),"Unexpected packs at start");
        var packs=PackLibrary.catalog();
        check(packs.size()>=10,"Popular catalog size");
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
            pick(c,s,catalog("mace-but-3d-resourcepack"));
            c.waitFor(mc->mc.getResourcePackRepository().isAvailable(catalog("mace-but-3d-resourcepack")),1000);
            c.waitTicks(4);
            apply(c,s);
            check(current.equals(EMPTY.select(MACE,catalog("mace-but-3d-resourcepack"))),"One-click 3D download");
            c.runOnClient(mc->{
                var state=new ItemStackRenderState();
                mc.getItemModelResolver().updateForLiving(state,new ItemStack(Items.MACE),ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,mc.player);
                check(maceSprite(state).equals("item/mace_in_hand"),"Standalone 3D mace");
            });
            tap(c,s.x+30,s.y+s.h-20);
            apply(c,s);
            tap(c,s.tabX(0)+7,s.bar+7);
            tap(c,s.x+s.w-35,s.sub+7);
            c.waitFor(mc->packs.stream().allMatch(p->mc.getResourcePackRepository().isAvailable(p.id())),3200);
            c.runOnClient(mc->{
                for(var p:packs)check(mc.getResourcePackRepository().getPack(p.id()).getCompatibility().isCompatible(),p.name());
            });
            snapPages(c,s,"80-installed");
        }else{
            fixtures(c.computeOnClient(Minecraft::getResourcePackDirectory));
            tap(c,s.sourceX(1)+7,s.y+19);
            tap(c,s.x+s.w-35,s.sub+7);
        }
        var base=live?catalog("marlowww-plus"):BASE;
        var sword=live?catalog("short-pvp-swords"):OTHER;
        var mace=live?catalog("mace-fusion"):ALT;
        var blocks=live?catalog("pvp"):OTHER;
        var external=live?catalog("lumin16x"):ALT;
        pick(c,s,base);
        tap(c,s.tabX(1)+8,s.bar+7);
        snapPages(c,s,"81-pvp-swords");
        pick(c,s,sword);
        tap(c,s.slotX(1)+8,s.sub+7);
        pick(c,s,mace);
        snapPages(c,s,"82-maces");
        tap(c,s.tabX(2)+8,s.bar+7);
        check(s.slot==BLOCKS,"Block tab");
        int first=show(c,s,external);
        tap(c,s.cardX(first)+s.cw/3,s.cardY(first)+s.ch/3);
        int second=show(c,s,blocks);
        tap(c,s.cardX(second)+2*s.cw/3,s.cardY(second)+2*s.ch/3);
        snapPages(c,s,"83-pack-blocks");
        check(current.equals(EMPTY),"Choice leaked before apply");
        apply(c,s);
        check(current.equals(EMPTY.select(null,base).select(SWORD,sword).select(MACE,mace).select(BLOCKS,blocks)),
            "Mixed pack state "+current);
        c.runOnClient(mc->{
            check(selected.equals(List.copyOf(mc.getResourcePackRepository().getSelectedIds())),"Modified vanilla list");
            if(live){
                check(mc.getResourceManager().getResource(Identifier.withDefaultNamespace("models/item/mace_spike.json")).isPresent(),"Missing 3D mace");
            }else{
                check(mc.getResourceManager().getResource(PEARL.files.getFirst()).orElseThrow().sourcePackId().equals(BASE),"Whole ZIP missing");
                check(Arrays.equals(image(mc,SWORD),image(mc,stone)),"Mixed sword missing");
                check(!Arrays.equals(image(mc,MACE),image(mc,PEARL)),"Mixed mace missing");
            }
        });
        tap(c,s.sourceX(0)+7,s.y+19);
        tap(c,s.tabX(0)+7,s.bar+7);
        c.getInput().resizeWindow(640,480);c.waitTicks(3);
        var last=c.computeOnClient(mc->s.keys().getLast());
        show(c,s,last);
        snap(c,"84-pack-compact");
        check(s.page>0,"Expected paged catalog at compact size");
        show(c,s,c.computeOnClient(mc->s.keys().getFirst()));
        check(s.page==0,"Manual pagination on the catalog");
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
        tap(c,s.sourceX(live?0:1)+10,s.y+19);
        tap(c,s.tabX(2)+8,s.bar+7);
        pick(c,s,external);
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
        if(live&&!"1".equals(System.getenv("VISIONMOD_PACK_MIX_ONLY"))){
            tap(c,s.sourceX(0)+10,s.y+19);
            tap(c,s.tabX(0)+7,s.bar+7);
            for(var p:packs){
                pick(c,s,p.id());
                apply(c,s);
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
        String cache=System.getenv("VISIONMOD_PACK_CACHE");
        if(!live&&cache!=null)cachedPacks(c,s,world,Path.of(cache));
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
