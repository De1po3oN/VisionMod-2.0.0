package com.visionmod;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.EditBox;
import org.lwjgl.glfw.GLFW;
import static com.visionmod.GuiTestInput.*;

/** Real input and framebuffer captures at minimum, ordinary and desktop GUI sizes. */
final class VisionGuiDesignGameTest {
    // Capture the CPU work building a dashboard frame separately from GPU and tick time.
    private static void sampleMenu(net.minecraft.client.Minecraft mc){
        class Count extends net.minecraft.client.gui.render.state.GuiRenderState {
            int submissions;
            @Override public void submitGuiElement(net.minecraft.client.gui.render.state.GuiElementRenderState item){
                submissions++;
                super.submitGuiElement(item);
            }
        }
        long[] elapsed=new long[60];
        var state=new Count();
        for(int i=-20;i<elapsed.length;i++){
            state.reset();state.submissions=0;
            var g=new net.minecraft.client.gui.GuiGraphics(mc,state,0,0);
            long start=System.nanoTime();
            mc.screen.render(g,205+i,96,0);
            if(i>=0)elapsed[i]=System.nanoTime()-start;
        }
        java.util.Arrays.sort(elapsed);
        check(state.submissions<300,"Excess dashboard element submissions: "+state.submissions);
        System.out.println("[VisionMod][MENU_COST] 12 cards, submissions="+state.submissions+
            ", median_us="+elapsed[30]/1000+", p95_us="+elapsed[56]/1000);
    }

    static void run(ClientGameTestContext context)throws Exception{
        int scale=context.computeOnClient(mc->mc.options.guiScale().get());
        int palette=VisionMenuTheme.palette();
        context.setScreen(()->null);context.runOnClient(mc->mc.options.guiScale().set(2));
        try{
            int[][] sizes={{640,480},{1280,720},{1440,900}};
            String[] names={"31-gui-compact","32-gui-standard","33-gui-desktop"};
            for(int stage=0;stage<sizes.length;stage++){
                context.getInput().resizeWindow(sizes[stage][0],sizes[stage][1]);context.waitTicks(2);
                context.setScreen(VisionDashboardScreen::new);context.waitTicks(3);
                DashboardLayout layout=context.computeOnClient(mc->DashboardLayout.of(mc.screen.width,mc.screen.height));
                int left=context.computeOnClient(mc->(mc.screen.width-layout.width())/2),top=context.computeOnClient(mc->(mc.screen.height-layout.height())/2);
                int minimum=stage==0?4:stage==1?9:12;
                check(layout.cards()>=minimum,"Dashboard wastes space at "+sizes[stage][0]+"x"+sizes[stage][1]);
                boolean before=context.computeOnClient(mc->VisionModClient.fullBright);
                click(context,left+layout.cardLeft(0)+15,top+layout.cardTop(0)+15,0);context.waitTicks(1);
                context.runOnClient(mc->check(VisionModClient.fullBright!=before,"Visible card click missed its toggle"));
                click(context,left+layout.cardLeft(0)+15,top+layout.cardTop(0)+15,0);context.waitTicks(1);
                click(context,left+20,top+layout.tabTop(3)+layout.tabHeight()/2,0);context.waitTicks(1);
                context.runOnClient(mc->check((int)field(mc.screen,"category")==3,"Visible navigation icon missed its category"));
                // The padded search surface is clickable, including outside EditBox's text bounds.
                click(context,left+layout.searchLeft()+3,top+layout.searchTop()+3,0);
                context.getInput().typeChars("free look");context.waitTicks(2);
                context.runOnClient(mc->{
                    check(((EditBox)field(mc.screen,"search")).getValue().equals("free look"),"Search padding did not focus the input");
                    check(((java.util.List<?>)field(mc.screen,"cachedModules")).size()==1,"Typed search did not filter modules");
                });
                click(context,left+layout.searchLeft()+layout.searchWidth()-13,top+layout.searchTop()+12,0);context.waitTicks(1);
                context.runOnClient(mc->check(((EditBox)field(mc.screen,"search")).getValue().isEmpty(),"Search clear button did not clear the query"));
                click(context,left+20,top+layout.tabTop(0)+layout.tabHeight()/2,0);context.waitTicks(5);
                move(context,left+layout.cardLeft(0)+20,top+layout.cardTop(0)+15);
                context.runOnClient(mc->mc.getToastManager().clear());
                context.waitTicks(2);
                VisualWorldGameTest.capture(context,names[stage]);
                // Interface has enough modules for a second page at all three sizes.
                click(context,left+20,top+layout.tabTop(1)+layout.tabHeight()/2,0);
                context.waitTicks(4);
                VisualWorldGameTest.capture(context,names[stage]+"-full");
                if(stage==2)context.runOnClient(VisionGuiDesignGameTest::sampleMenu);
                context.runOnClient(mc->{
                    var menu=(VisionDashboardScreen)mc.screen;
                    int x=left+layout.cardLeft(0)+12,y=top+layout.cardTop(0)+12;
                    menu.mouseScrolled(x,y,0,-1);
                    check((int)field(menu,"page")==1,"Scroll did not show next page");
                    menu.mouseScrolled(x,y,0,1);
                    check((int)field(menu,"page")==0,"Scroll did not return to first page");
                    menu.keyPressed(new net.minecraft.client.input.KeyEvent(GLFW.GLFW_KEY_F,0,GLFW.GLFW_MOD_CONTROL));
                    check(((EditBox)field(menu,"search")).isFocused(),"Ctrl+F did not focus search");
                });
                click(context,left+20,top+layout.tabTop(0)+layout.tabHeight()/2,0);
                context.waitTicks(1);
                int gear=layout.dense()?14:18;
                click(context,left+layout.cardLeft(0)+layout.cardWidth()-gear/2-8,
                    top+layout.cardTop(0)+layout.cardHeight()-gear/2-6,0);context.waitTicks(1);
                context.runOnClient(mc->{
                    check(field(mc.screen,"details")!=null,"Visible settings button did not open module details");
                    check(VisionModClient.fullBright==before,"Settings button toggled the module instead of opening details");
                });
                context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);context.waitTicks(1);
            }
            // Keep at least three pages so both directions are enabled on page two.
            context.getInput().resizeWindow(854,540);
            context.waitTicks(2);
            context.setScreen(VisionVaultScreen::new);
            context.waitTicks(2);
            int[] arrows=context.computeOnClient(mc->{
                var screen=(VisionVaultScreen)mc.screen;
                return new int[]{screen.x+30,screen.x+62,screen.y+screen.h-19};
            });
            click(context,arrows[0],arrows[2],0);
            context.runOnClient(mc->check((int)field(mc.screen,"page")==0,"Disabled left arrow moved the page"));
            click(context,arrows[1],arrows[2],0);
            context.waitTicks(4);
            context.runOnClient(mc->check((int)field(mc.screen,"page")==1,"Right arrow missed page two"));
            VisualWorldGameTest.capture(context,"arrow-right");
            move(context,arrows[0],arrows[2]);
            context.waitTicks(4);
            VisualWorldGameTest.capture(context,"arrow-left");
            click(context,arrows[0],arrows[2],0);
            context.runOnClient(mc->check((int)field(mc.screen,"page")==0,"Left arrow missed page one"));
            context.getInput().resizeWindow(1440,900);
            context.waitTicks(2);
            context.setScreen(VisionAppearanceScreen::new);context.waitTicks(3);
            VisualWorldGameTest.capture(context,"34-gui-appearance");
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);context.waitTicks(2);
            context.runOnClient(mc->VisionMenuTheme.setPalette(2));context.waitTicks(4);
            VisualWorldGameTest.capture(context,"35-gui-mint-theme");
            Object screen=context.computeOnClient(mc->mc.screen);
            context.getInput().pressKey(GLFW.GLFW_KEY_RIGHT_SHIFT);context.waitTicks(2);
            context.runOnClient(mc->check(mc.screen==null,"Redesigned GUI did not close with the menu key"));
            context.getInput().pressKey(GLFW.GLFW_KEY_RIGHT_SHIFT);context.waitTicks(2);
            context.runOnClient(mc->check(mc.screen==screen,"Redesigned GUI lost its session instance"));
            System.out.println("[VisionMod][GUI_DESIGN] PASS: 4/9/12 module slots, 640/1280/1440 framebuffers, actual module/category/search-padding/clear clicks, appearance/theme and menu-key session");
        }finally{
            context.setScreen(()->null);context.runOnClient(mc->{mc.options.guiScale().set(scale);VisionMenuTheme.setPalette(palette);});
            context.getInput().resizeWindow(854,480);context.waitTicks(2);
        }
    }
}
