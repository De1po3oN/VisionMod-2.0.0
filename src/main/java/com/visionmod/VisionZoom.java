package com.visionmod;

import net.minecraft.client.Minecraft;

/** Local zoom is transient. Wheel input never edits the saved starting preset. */
public final class VisionZoom {
    private static final ZoomMotion motion = new ZoomMotion();

    private VisionZoom() {}

    private static boolean gameplay(Minecraft mc) {
        return VisionModClient.enabled && VisionExtras.zoom && mc.level != null && mc.player != null
            && mc.screen == null && mc.getOverlay() == null && mc.isWindowActive() && !mc.isPaused();
    }

    public static void reset() {
        motion.reset();
        VisionExtras.zoomHeld = false;
    }

    public static void frame(Minecraft mc) {
        if (!gameplay(mc)) {
            reset();
            return;
        }
        update(mc, 0);
    }

    public static float factor(Minecraft mc) {
        return gameplay(mc) ? motion.factor() : 1f;
    }

    public static boolean scroll(Minecraft mc, double vertical) {
        if (!gameplay(mc)) return false;
        double delta = mc.options.discreteMouseScroll().get() ? Math.signum(vertical) : vertical;
        update(mc, delta * mc.options.mouseWheelSensitivity().get());
        return motion.held();
    }

    private static void update(Minecraft mc, double delta) {
        // Query the actual binding on input too: a wheel event can arrive before
        // the first frame after pressing or releasing the key.
        boolean down = VisionHotkeys.holding(VisionHotkeys.extra(4), mc);
        motion.update(System.nanoTime(), down, VisionExtras.zoomFactor, delta);
        VisionExtras.zoomHeld = down;
    }
}
