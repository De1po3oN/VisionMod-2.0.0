package com.visionmod;

import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

public final class VisionHandPositionScreen extends VisionPanelScreen {
    private final VisionAppearanceScreen parent;
    private boolean offHand;
    private boolean dirty;

    public VisionHandPositionScreen(VisionAppearanceScreen parent) {
        super("ПОЛОЖЕНИЕ РУК");
        this.parent = parent;
    }

    @Override protected void build() {
        int top = layout.bodyTop();
        addRenderableWidget(Button.builder(Component.literal(offHand ? "Вторая рука" : "Основная рука"), button -> {
            offHand = !offHand;
            rebuildWidgets();
        }).bounds(x+16, top, w-32, 20).build());
        HandOffset hand = selected();
        addRenderableWidget(new AxisSlider(top+25, 0, "X · вправо", hand.x()));
        addRenderableWidget(new AxisSlider(top+49, 1, "Y · вверх", hand.y()));
        addRenderableWidget(new AxisSlider(top+73, 2, "Z · к камере", hand.z()));
        addRenderableWidget(Button.builder(Component.literal("Сбросить эту руку"), button -> {
            set(HandOffset.ZERO);
            rebuildWidgets();
        }).bounds(x+16, top+100, w-32, 20).build());
    }

    private HandOffset selected() { return offHand ? VisionAppearance.offHand : VisionAppearance.mainHand; }

    private void set(HandOffset offset) {
        if (offHand) VisionAppearance.offHand = offset;
        else VisionAppearance.mainHand = offset;
        dirty = true;
    }

    @Override public void removed() {
        if (dirty) VisionAppearance.save();
        dirty = false;
        super.removed();
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override protected void draw(GuiGraphics g, int mx, int my, float delta) {}

    private final class AxisSlider extends AbstractSliderButton {
        private final int axis;
        private final String label;

        AxisSlider(int top, int axis, String label, int initial) {
            super(VisionHandPositionScreen.this.x+16, top, VisionHandPositionScreen.this.w-32, 20,
                Component.empty(), (initial+100)/200.0);
            this.axis = axis;
            this.label = label;
            updateMessage();
        }

        private int units() { return (int)Math.round(value*200)-100; }

        @Override protected void updateMessage() {
            setMessage(Component.literal(String.format(Locale.ROOT, "%s   %+.2f", label, units()/100.0)));
        }

        @Override protected void applyValue() {
            HandOffset hand = selected();
            set(switch (axis) {
                case 0 -> new HandOffset(units(), hand.y(), hand.z());
                case 1 -> new HandOffset(hand.x(), units(), hand.z());
                default -> new HandOffset(hand.x(), hand.y(), units());
            });
        }
    }
}
