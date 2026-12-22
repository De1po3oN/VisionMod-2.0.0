package com.visionmod;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** A single gameplay press, delivered exclusively through Minecraft's own input loop. */
public final class TapeMouse {
    private static TapeInterval settings = TapeInterval.DEFAULT;
    private static TapeInterval.Timer timer = new TapeInterval.Timer(settings);
    private static boolean enabled, pending;

    private TapeMouse() {}

    static boolean enabled() { return enabled; }
    static boolean right() { return settings.right(); }
    static int amount() { return settings.amount(); }
    static int unit() { return settings.unit(); }
    static TapeInterval settings() { return settings; }

    static void configure(boolean right, int amount, int unit) {
        setInterval(new TapeInterval(right, amount, unit));
        VisionAdvanced.save();
    }

    private static void setInterval(TapeInterval interval) {
        settings = interval;
        timer = new TapeInterval.Timer(interval);
        pending = false;
    }

    static void restore(TapeInterval interval) {
        enabled = false;
        setInterval(interval);
    }

    static void toggle() {
        enabled = !enabled;
        reset();
        var mc = Minecraft.getInstance();
        if (mc.player != null && mc.screen == null)
            mc.player.displayClientMessage(Component.literal("Tape Mouse · " + (enabled ? settings.label() : "выкл")), true);
    }

    private static void reset() {
        pending = false;
        timer.reset();
    }

    static void stop() {
        enabled = false;
        reset();
    }

    private static boolean ready(Minecraft mc) {
        return VisionModClient.enabled && mc.level != null && mc.gameMode != null
            && mc.player != null && mc.player.isAlive() && !mc.player.isSpectator()
            && mc.screen == null && mc.getOverlay() == null && !mc.isPaused()
            && mc.isWindowActive() && mc.mouseHandler.isMouseGrabbed();
    }

    static void tick(Minecraft mc) {
        if (!enabled) return;
        if (mc.player == null || mc.level == null || !mc.player.isAlive() || mc.player.isSpectator()) {
            stop();
            return;
        }
        if (!ready(mc)) {
            reset();
            return;
        }
        pending = timer.due(System.nanoTime());
    }

    /** Consume at most one press, even inside vanilla's while(consumeClick()) loops.
     * Respect real input and screens opened earlier in the very same tick. */
    public static boolean consume(Minecraft mc, KeyMapping key, boolean physical) {
        if (!pending || key != (right() ? mc.options.keyUse : mc.options.keyAttack)) return physical;
        pending = false;
        // Yield to the player's own input without restarting long (e.g. minute) intervals.
        if (physical || !ready(mc) || mc.player.isUsingItem() || mc.player.isHandsBusy()
                || mc.options.keyAttack.isDown() || mc.options.keyUse.isDown()) return physical;
        VisionExtras.clicked(!right(),right());
        return true;
    }
}
