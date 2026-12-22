package com.visionmod;

import java.lang.reflect.Method;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import static com.visionmod.GuiTestInput.check;

/** Test the transformed world camera and vanilla wheel routing through real GLFW input. */
final class VisionZoomGameTest {
    private static final int C = GLFW.GLFW_KEY_C;

    private static float fov(Minecraft mc, Method method) {
        try {
            return (float)method.invoke(mc.gameRenderer, mc.gameRenderer.getMainCamera(), 1f, true);
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(ex);
        }
    }

    private static int selected(ClientGameTestContext c) {
        return c.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot());
    }

    private static final class ScrollScreen extends Screen {
        boolean scrolled;
        ScrollScreen() { super(Component.literal("Zoom input test")); }
        @Override public boolean isPauseScreen() { return false; }
        @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
            scrolled = vertical != 0;
            return true;
        }
    }

    private static void targetRange(TestSingleplayerContext world) {
        var server = world.getServer();
        server.runCommand("tp @p 0.5 -60 0.5 0 0");
        server.runCommand("fill -1 -61 1 1 -61 17 minecraft:dirt_path");
        server.runCommand("fill -3 -60 19 3 -60 19 minecraft:stone_bricks");
        server.runCommand("fill -3 -59 19 3 -57 19 minecraft:spruce_planks");
        server.runCommand("fill -4 -56 18 4 -56 20 minecraft:dark_oak_slab");
        server.runCommand("fill -1 -60 18 1 -58 18 minecraft:hay_block");
        server.runCommand("setblock 0 -59 18 minecraft:target");
        for (int side : new int[]{-1, 1}) {
            int post = side * 3, tree = side * 8;
            server.runCommand("fill " + post + " -60 18 " + post + " -57 18 minecraft:stripped_spruce_log");
            server.runCommand("setblock " + (side*2) + " -57 18 minecraft:lantern[hanging=true]");
            server.runCommand("fill " + (tree-3) + " -57 17 " + (tree+3) + " -55 22 minecraft:cherry_leaves[persistent=true]");
            server.runCommand("fill " + (tree-2) + " -54 18 " + (tree+2) + " -54 21 minecraft:cherry_leaves[persistent=true]");
            server.runCommand("fill " + tree + " -60 19 " + tree + " -56 19 minecraft:cherry_log");
            for (int z : new int[]{5, 10, 15}) {
                int x = side*2;
                server.runCommand("setblock " + x + " -60 " + z + " minecraft:spruce_fence");
                server.runCommand("setblock " + x + " -59 " + z + " minecraft:lantern");
            }
        }
    }

    static void run(ClientGameTestContext c, TestSingleplayerContext world) throws Exception {
        var getFov = GameRenderer.class.getDeclaredMethod("getFov", Camera.class, float.class, boolean.class);
        getFov.setAccessible(true);
        var old = c.computeOnClient(mc -> new boolean[]{VisionModClient.enabled, VisionExtras.zoom,
            mc.options.hideGui, VisionAppearance.animations});
        int[] window = c.computeOnClient(mc -> new int[]{mc.getWindow().getScreenWidth(), mc.getWindow().getScreenHeight()});
        var oldView = c.computeOnClient(mc -> mc.options.getCameraType());
        float factor = VisionExtras.zoomFactor;
        int originalSlot = selected(c);
        int[] keys = VisionHotkeys.snapshot();
        int zoom = VisionHotkeys.extra(4);
        try {
            c.getInput().resizeWindow(1280,720);
            c.runOnClient(mc -> {
                VisionModClient.enabled = VisionExtras.zoom = VisionAppearance.animations = true;
                VisionExtras.zoomFactor = .35f;
                VisionHotkeys.assign(zoom, C);
                mc.setWindowActive(true);
                mc.mouseHandler.grabMouse();
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.options.hideGui = true;
            });
            targetRange(world);
            world.getClientWorld().waitForChunksRender();
            c.waitTicks(15);
            float normal = c.computeOnClient(mc -> fov(mc,getFov));
            float preset = normal * .35f;
            VisualWorldGameTest.capture(c,"152-normal");
            c.getInput().holdKey(C);
            c.waitFor(mc -> Math.abs(fov(mc,getFov) - preset) < .3f, 60);
            VisualWorldGameTest.capture(c,"153-zoom");
            c.getInput().scroll(3);
            c.waitFor(mc -> fov(mc,getFov) < preset * .95f, 40);
            c.waitTicks(12);
            float near = c.computeOnClient(mc -> fov(mc,getFov));
            check(near > 0 && near < preset && selected(c) == originalSlot, "Wheel up changed the slot or lost zoom");
            VisualWorldGameTest.capture(c,"154-wheel");
            c.getInput().scroll(-1);
            c.waitFor(mc -> fov(mc,getFov) > near + .2f, 40);
            check(selected(c) == originalSlot && VisionExtras.zoomFactor == .35f, "Wheel down changed the slot or saved preset");
            c.getInput().releaseKey(C);
            c.getInput().scroll(1);
            c.waitFor(mc -> mc.player.getInventory().getSelectedSlot() != originalSlot, 10);
            c.waitFor(mc -> Math.abs(fov(mc,getFov) - normal) < .3f, 60);
            int after = selected(c);
            c.getInput().holdKey(C);
            c.waitFor(mc -> Math.abs(fov(mc,getFov) - preset) < .3f, 60);
            c.setScreen(ScrollScreen::new);
            c.waitTicks(2);
            c.getInput().scroll(-1);
            c.waitFor(mc -> mc.screen instanceof ScrollScreen s && s.scrolled, 10);
            check(selected(c) == after, "Menu scroll changed the hotbar");
            c.getInput().releaseKey(C);
            c.setScreen(() -> null);
            c.runOnClient(mc -> {
                mc.mouseHandler.grabMouse();
                VisionExtras.zoom = false;
            });
            c.waitFor(mc -> Math.abs(fov(mc,getFov) - normal) < .3f, 60);
            c.getInput().holdKey(C);
            c.waitTicks(3);
            c.getInput().scroll(-1);
            c.waitFor(mc -> mc.player.getInventory().getSelectedSlot() != after, 10);
            c.runOnClient(mc -> check(Math.abs(fov(mc,getFov) - normal) < .3f, "Disabled zoom modified world FOV"));
            System.out.println("[VisionMod][ZOOM] PASS: FOV " + normal + " -> " + preset + " -> " + near
                + ", both directions, release, reset, menu and disabled wheel routing");
        } finally {
            c.getInput().releaseKey(C);
            c.setScreen(() -> null);
            c.runOnClient(mc -> {
                VisionHotkeys.replaceAll(keys);
                VisionModClient.enabled = old[0];
                VisionExtras.zoom = old[1];
                mc.options.hideGui = old[2];
                VisionAppearance.animations = old[3];
                VisionExtras.zoomFactor = factor;
                mc.options.setCameraType(oldView);
                mc.player.getInventory().setSelectedSlot(originalSlot);
            });
            c.getInput().resizeWindow(window[0], window[1]);
        }
    }
}
