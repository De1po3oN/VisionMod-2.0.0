package com.visionmod;

import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.debug.DebugScreenEntries;
import net.minecraft.client.gui.components.debug.DebugScreenEntryStatus;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.debug.DebugRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.CuboidGizmo;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.SimpleGizmoCollector;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;
import static com.visionmod.GuiTestInput.*;
import static com.visionmod.VisionFilter.*;
import static com.visionmod.VisionFilter.Group.*;

final class VisionFilterGameTest {
    private static final BlockPos BENCH=new BlockPos(5,-59,15);
    private static final int CYAN=0xFF00FFFF, WHITE=0xFFFFFFFF;

    private static void open(ClientGameTestContext c,String name,VisionFilter filter){
        var panel=VisionBindingGameTest.open(c,name);
        click(c,panel.x()+12,panel.center(0),0);
        click(c,panel.x()+12,panel.center(2),0);
        c.waitTicks(2);
        c.runOnClient(mc->check(mc.screen instanceof VisionFilterScreen screen && screen.filter==filter && filter.enabled,
            "Failed to enable and open "+name));
    }

    private static void toggle(ClientGameTestContext c,Group group){
        int[] pos=c.computeOnClient(mc->{
            var screen=(VisionFilterScreen)mc.screen;
            int i=screen.filter.groups.indexOf(group);
            return new int[]{screen.left(i)+15,screen.top(i)+9};
        });
        click(c,pos[0],pos[1],0);
        c.waitTicks(1);
    }

    private static void colorButton(ClientGameTestContext c,int button){
        int[] pos=c.computeOnClient(mc->{
            var screen=(VisionFilterScreen)mc.screen;
            return new int[]{screen.colorX()+10,screen.y+screen.h-19};
        });
        click(c,pos[0],pos[1],button);
        c.waitTicks(2);
    }

    private static void chooseColor(ClientGameTestContext c)throws Exception{
        colorButton(c,0);
        c.runOnClient(mc->{
            check(mc.screen instanceof OreColorPickerScreen,"Hitbox palette not open");
            ((EditBox)field(mc.screen,"field")).setValue("#00FFFF");
            check(VisionAdvanced.hitboxColor==CYAN,"Invalid hitbox HEX value");
        });
        move(c,3,3);c.waitTicks(2);
        VisualWorldGameTest.capture(c,"73-hitbox-color");
        c.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);c.waitTicks(2);
        c.runOnClient(mc->{
            check(mc.screen instanceof VisionFilterScreen screen && screen.filter==HITBOXES,"Palette lost hitbox editor");
            VisionAdvanced.hitboxColor=WHITE;
            VisionAdvanced.load();
            check(VisionAdvanced.hitboxColor==CYAN,"Hitbox palette did not save immediately");
        });
    }

    private static void menus(ClientGameTestContext c)throws Exception{
        c.getInput().resizeWindow(1440,900);c.waitTicks(3);
        open(c,"Hitboxes",HITBOXES);
        toggle(c,ANIMALS);
        chooseColor(c);
        move(c,3,3);c.waitTicks(3);
        VisualWorldGameTest.capture(c,"73-hitbox-groups");
        c.getInput().resizeWindow(640,480);c.waitTicks(3);
        VisualWorldGameTest.capture(c,"73-hitbox-compact");
        colorButton(c,1);
        c.runOnClient(mc->check(VisionAdvanced.hitboxColor==WHITE && HITBOXES.enabled &&
            HITBOXES.selected.equals(java.util.EnumSet.of(ANIMALS,PLAYERS)),"Right click must reset only the hitbox color"));
        colorButton(c,0);
        c.runOnClient(mc->{
            var hex=(EditBox)field(mc.screen,"field");
            check(hex.getValue().equals("#FFFFFF"),"Palette was not reset");
            hex.setValue("#00FFFF");
        });
        c.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);c.waitTicks(2);
        c.setScreen(()->null);
        c.getInput().resizeWindow(1440,900);c.waitTicks(3);
        open(c,"no intract",NO_INTERACT);
        toggle(c,CRAFTING);
        move(c,3,3);c.waitTicks(3);
        VisualWorldGameTest.capture(c,"74-no-interact");
        c.runOnClient(mc->{
            check(NO_INTERACT.selected.contains(CHESTS) && !NO_INTERACT.selected.contains(CRAFTING),"Independent block toggles");
            try {
                VisionProfiles.save("filter-test");
                for(var filter:VisionFilter.values()){filter.enabled=false;filter.selected.clear();}
                VisionAdvanced.hitboxColor=WHITE;
                VisionAdvanced.load();
                check(VisionAdvanced.hitboxColor==CYAN && HITBOXES.enabled && HITBOXES.selected.contains(ANIMALS) && NO_INTERACT.enabled &&
                    !NO_INTERACT.selected.contains(CRAFTING) && NO_INTERACT.selected.contains(CHESTS),"Advanced filter config");
                for(var filter:VisionFilter.values()){filter.enabled=false;filter.resetSelection();}
                VisionAdvanced.hitboxColor=WHITE;
                VisionAdvanced.save();
                VisionProfiles.load("filter-test");
                VisionProfiles.delete("filter-test");
                check(VisionAdvanced.hitboxColor==CYAN && HITBOXES.enabled && HITBOXES.selected.contains(ANIMALS) && NO_INTERACT.enabled &&
                    !NO_INTERACT.selected.contains(CRAFTING) && NO_INTERACT.selected.contains(CHESTS),"Filter profile roundtrip");
            }catch(Exception e){throw new AssertionError(e);}
        });
        c.getInput().resizeWindow(640,480);c.waitTicks(3);
        toggle(c,CRAFTING);
        toggle(c,BEDS);
        c.runOnClient(mc->check(NO_INTERACT.selected.contains(BEDS)&&NO_INTERACT.selected.contains(CRAFTING),"Compact buttons"));
        move(c,3,3);c.waitTicks(2);
        VisualWorldGameTest.capture(c,"75-filters-compact");
        c.setScreen(()->null);c.getInput().resizeWindow(1280,720);c.waitTicks(3);
    }

    private static List<CuboidGizmo> boxes(Minecraft mc,DebugRenderer debug){
        var collector=new SimpleGizmoCollector();
        var frustum=new Frustum(new Matrix4f(),new Matrix4f().scaling(.1f));
        var pos=mc.player.position();
        frustum.prepare(pos.x,pos.y,pos.z);
        try(var capture=Gizmos.withCollector(collector)){
            debug.emitGizmos(frustum,pos.x,pos.y,pos.z,1f);
        }
        return collector.getGizmos().stream().map(g->g.gizmo()).filter(CuboidGizmo.class::isInstance)
            .map(CuboidGizmo.class::cast).toList();
    }

    private static void expect(List<CuboidGizmo> boxes,Entity entity,Integer... strokes){
        var actual=boxes.stream().filter(b->b.aabb().getCenter().distanceTo(entity.getBoundingBox().getCenter())<.001)
            .map(b->b.style().stroke()).toList();
        check(actual.equals(List.of(strokes)),entity.getType()+" hitbox strokes "+actual+" expected "+List.of(strokes));
    }

    private static void render(Minecraft mc,Entity pig,Entity villager){
        var id=DebugScreenEntries.ENTITY_HITBOXES;
        var status=mc.debugEntries.getStatus(id);
        try {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.debugEntries.setStatus(id,DebugScreenEntryStatus.NEVER);
            var debug=mc.levelRenderer.debugRenderer;
            debug.refreshRendererList();
            var first=boxes(mc,debug);
            expect(first,mc.player,CYAN);expect(first,pig,CYAN);expect(first,villager);
            HITBOXES.selected.remove(ANIMALS);HITBOXES.selected.add(VILLAGERS);
            var second=boxes(mc,debug);
            expect(second,mc.player,CYAN);expect(second,pig);expect(second,villager,CYAN);
            VisionModClient.enabled=false;
            expect(boxes(mc,debug),mc.player);
            VisionModClient.enabled=true;
            mc.debugEntries.setStatus(id,DebugScreenEntryStatus.ALWAYS_ON);
            debug.refreshRendererList();
            var nativeBoxes=boxes(mc,debug);
            expect(nativeBoxes,mc.player,CYAN);expect(nativeBoxes,pig);expect(nativeBoxes,villager,CYAN);
            VisionModClient.enabled=false;
            expect(boxes(mc,debug),pig,WHITE);
            VisionModClient.enabled=true;
            HITBOXES.enabled=false;
            expect(boxes(mc,debug),pig,WHITE);
        } finally {
            mc.debugEntries.setStatus(id,status);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            VisionModClient.enabled=true;
            HITBOXES.enabled=true;HITBOXES.resetSelection();HITBOXES.selected.add(ANIMALS);
        }
    }

    private static void mappings(Minecraft mc){
        check(target(mc.player)==PLAYERS,"Player type");
        var types=List.of(EntityType.PIG,EntityType.SALMON,EntityType.HUSK,EntityType.VILLAGER,EntityType.IRON_GOLEM,
            EntityType.ITEM,EntityType.ARROW,EntityType.MINECART,EntityType.END_CRYSTAL,EntityType.ARMOR_STAND);
        var groups=List.of(ANIMALS,ANIMALS,MONSTERS,VILLAGERS,HELPERS,ITEMS,PROJECTILES,VEHICLES,CRYSTALS,OTHER);
        for(int i=0;i<types.size();i++){
            var entity=types.get(i).create(mc.level,EntitySpawnReason.COMMAND);
            check(entity!=null && target(entity)==groups.get(i),"Group for "+types.get(i));
        }
        check(block(Blocks.CHEST)==CHESTS && block(Blocks.ENDER_CHEST)==CHESTS && block(Blocks.COPPER_CHEST)==CHESTS &&
            block(Blocks.TRAPPED_CHEST)==CHESTS && block(Blocks.BARREL)==STORAGE && block(Blocks.BLUE_SHULKER_BOX)==STORAGE,"Containers");
        check(block(Blocks.CRAFTING_TABLE)==CRAFTING && block(Blocks.SMITHING_TABLE)==STATIONS &&
            block(Blocks.ANVIL)==STATIONS && block(Blocks.SMOKER)==FURNACES && block(Blocks.BREWING_STAND)==FURNACES &&
            block(Blocks.DROPPER)==MACHINES && block(Blocks.LECTERN)==SPECIAL,"Workstations");
        check(block(Blocks.OAK_TRAPDOOR)==DOORS && block(Blocks.LEVER)==SWITCHES && block(Blocks.BLUE_BED)==BEDS &&
            block(Blocks.STONE)==null && block(Blocks.VAULT)==null,"Optional and unrelated blocks");
    }

    private static Entity find(Minecraft mc,EntityType<?> type){
        for(var e:mc.level.entitiesForRendering())if(e.getType()==type && e.distanceTo(mc.player)<8)return e;
        return null;
    }

    private static void rightClick(ClientGameTestContext c,TestSingleplayerContext world,boolean open){
        c.waitTicks(5);
        c.runOnClient(mc->check(mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(BENCH),"Lost block target: "+mc.hitResult));
        c.getInput().pressMouse(1);c.waitTicks(5);
        if(open)c.waitFor(mc->mc.screen instanceof AbstractContainerScreen<?>,40);
        c.runOnClient(mc->check(open?mc.screen instanceof AbstractContainerScreen<?>:mc.screen==null,"Unexpected screen: "+mc.screen));
        world.getServer().runOnServer(server->{
            var p=server.getPlayerList().getPlayers().getFirst();
            check((p.containerMenu!=p.inventoryMenu)==open,"Server menu mismatch");
        });
        if(open){c.runOnClient(mc->mc.player.closeContainer());c.waitTicks(4);}
    }

    private static void captureHitboxes(ClientGameTestContext c)throws Exception{
        // The Fabric screenshot helper re-renders outside Minecraft's regular
        // per-frame gizmo pass. Read the completed frame directly.
        var result=new java.util.concurrent.CompletableFuture<Void>();
        var path=java.nio.file.Path.of("vision-world-captures","76-hitbox-animal.png");
        c.runOnClient(mc->net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget(),image->{
            try(image){image.writeToFile(path);result.complete(null);}
            catch(Exception e){result.completeExceptionally(e);}
        }));
        for(int i=0;i<30 && !result.isDone();i++)c.waitTicks(1);
        result.get(2,java.util.concurrent.TimeUnit.SECONDS);
        var collector=c.computeOnClient(mc->mc.levelRenderer.collectPerFrameGizmos());
        try{VisualWorldGameTest.capture(c,"77-hitbox-capture");}
        finally{c.runOnClient(mc->collector.close());}
        var frame=javax.imageio.ImageIO.read(path.toFile());
        int left=0,right=0;
        for(int y=frame.getHeight()/4;y<frame.getHeight()*4/5;y++)
            for(int x=frame.getWidth()/4;x<frame.getWidth()*3/4;x++){
                int rgb=frame.getRGB(x,y);
                if(((rgb>>16)&255)>22 || ((rgb>>8)&255)<233 || (rgb&255)<233)continue;
                if(x<frame.getWidth()/2-30)left++;
                if(x>frame.getWidth()/2+30)right++;
            }
        System.out.println("[VisionMod][HITBOX_PIXELS] villager="+left+" pig="+right);
        check(right>100 && left<right/5,"Unexpected hitbox pixels "+left+"/"+right);
    }

    private static void interactions(ClientGameTestContext c,TestSingleplayerContext world){
        var server=world.getServer();
        server.runCommand("tp @p 5.5 -60 12.5 0 2");
        server.runCommand("setblock 5 -60 15 stone");
        server.runCommand("setblock 5 -59 15 chest");
        c.waitFor(mc->mc.level.getBlockState(BENCH).is(Blocks.CHEST),60);
        rightClick(c,world,false);
        server.runCommand("item replace entity @p weapon.offhand with shield");
        c.waitFor(mc->mc.player.getOffhandItem().is(Items.SHIELD),40);
        c.getInput().holdMouse(1);
        try {c.waitFor(mc->mc.player.isUsingItem() && mc.player.getUseItem().is(Items.SHIELD) && mc.screen==null,20);}
        finally {c.getInput().releaseMouse(1);}
        server.runCommand("item replace entity @p weapon.offhand with air");
        server.runCommand("item replace entity @p weapon.mainhand with stone");
        c.waitFor(mc->mc.player.getMainHandItem().is(Items.STONE),40);
        c.getInput().holdShift();
        try {
            c.waitFor(mc->mc.player.isSecondaryUseActive(),20);
            rightClick(c,world,false);
            server.runOnServer(s->check(s.overworld().getBlockState(BENCH.north()).is(Blocks.STONE),"Sneak placement failed"));
        }finally{c.getInput().releaseShift();}
        server.runCommand("clear @p");
        server.runCommand("setblock 5 -59 14 air");
        c.runOnClient(mc->NO_INTERACT.enabled=false);
        rightClick(c,world,true);
        server.runCommand("setblock 5 -59 15 crafting_table");
        c.runOnClient(mc->NO_INTERACT.enabled=true);
        rightClick(c,world,false);
        c.runOnClient(mc->NO_INTERACT.selected.remove(CRAFTING));
        rightClick(c,world,true);
        c.runOnClient(mc->{NO_INTERACT.selected.add(CRAFTING);VisionModClient.enabled=false;});
        rightClick(c,world,true);
        server.runCommand("fill 5 -60 15 5 -59 15 air");
    }

    static void run(ClientGameTestContext c,TestSingleplayerContext world)throws Exception{
        int scale=c.computeOnClient(mc->mc.options.guiScale().get());
        int savedColor=c.computeOnClient(mc->VisionAdvanced.hitboxColor);
        var server=world.getServer();
        server.runCommand("tp @p 0.5 -60 12.5 0 9");
        server.runCommand("summon minecraft:pig -0.6 -60 16.5 {NoAI:1b,Tags:[\"filter_test\"]}");
        server.runCommand("summon minecraft:villager 1.6 -60 16.5 {NoAI:1b,Tags:[\"filter_test\"]}");
        c.waitFor(mc->mc.level!=null && mc.player!=null && mc.screen==null && find(mc,EntityType.PIG)!=null &&
            find(mc,EntityType.VILLAGER)!=null,150);
        c.runOnClient(mc->{mc.options.guiScale().set(2);mc.getToastManager().clear();VisionModClient.enabled=true;mappings(mc);});
        menus(c);
        c.runOnClient(mc->{
            render(mc,find(mc,EntityType.PIG),find(mc,EntityType.VILLAGER));
            mc.gui.getChat().clearMessages(false);
        });
        c.waitTicks(5);
        captureHitboxes(c);
        server.runCommand("kill @e[tag=filter_test]");
        c.runOnClient(mc->HITBOXES.enabled=false);
        interactions(c,world);
        c.runOnClient(mc->{
            VisionModClient.enabled=true;
            for(var filter:VisionFilter.values()){filter.enabled=false;filter.resetSelection();}
            VisionAdvanced.hitboxColor=savedColor;
            VisionAdvanced.save();
            mc.options.guiScale().set(scale);
        });
        c.getInput().resizeWindow(854,480);
        c.waitTicks(3);
        System.out.println("[VisionMod][FILTERS] PASS: GUI, palette, reset, config, profiles, hitbox geometry and color, F3+B, chest, crafting table, offhand, sneak placement and global OFF");
    }
}
