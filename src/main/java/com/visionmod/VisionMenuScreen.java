package com.visionmod;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** A single coordinate boundary for Vision panels, including native widgets and nested editors. */
abstract class VisionMenuScreen extends Screen {
    protected VisionMenuScreen(Component title) { super(title); }

    @Override public final void renderBackground(GuiGraphics g, int mx, int my, float delta) {}

    @Override public final void render(GuiGraphics g, int mx, int my, float delta) {
        VisionGuiTheme.backdrop(g, width, height);
        MenuScale scale = VisionAppearance.menuScale;
        if (scale.percent() == MenuScale.MAX) {
            renderMenu(g, mx, my, delta);
            return;
        }
        var pose = g.pose();
        pose.pushMatrix();
        try {
            float s = scale.factor();
            pose.translate(width * .5f * (1 - s), height * .5f * (1 - s));
            pose.scale(s, s);
            renderMenu(g, (int)Math.floor(scale.local(mx + .5, width)),
                (int)Math.floor(scale.local(my + .5, height)), delta);
        } finally {
            pose.popMatrix();
        }
    }

    protected void renderMenu(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
    }

    private MouseButtonEvent local(MouseButtonEvent e) {
        MenuScale scale = VisionAppearance.menuScale;
        if (scale.percent() == MenuScale.MAX) return e;
        return new MouseButtonEvent(scale.local(e.x(), width), scale.local(e.y(), height), e.buttonInfo());
    }

    @Override public final boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        return menuClicked(local(event), doubled);
    }
    @Override public final boolean mouseReleased(MouseButtonEvent event) {
        return menuReleased(local(event));
    }
    @Override public final boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        float s = VisionAppearance.menuScale.factor();
        return menuDragged(local(event), dx / s, dy / s);
    }
    @Override public final boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        MenuScale scale = VisionAppearance.menuScale;
        return menuScrolled(scale.local(x, width), scale.local(y, height), horizontal, vertical);
    }

    protected boolean menuClicked(MouseButtonEvent event, boolean doubled) {
        return super.mouseClicked(event, doubled);
    }
    protected boolean menuReleased(MouseButtonEvent event) {
        return super.mouseReleased(event);
    }
    protected boolean menuDragged(MouseButtonEvent event, double dx, double dy) {
        return super.mouseDragged(event, dx, dy);
    }
    protected boolean menuScrolled(double x, double y, double horizontal, double vertical) {
        return super.mouseScrolled(x, y, horizontal, vertical);
    }
}
