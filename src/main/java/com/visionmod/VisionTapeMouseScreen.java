package com.visionmod;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Keep the draft local so a partial number never changes the running timer. */
final class VisionTapeMouseScreen extends VisionPanelScreen {
    private static final String[] UNITS = {"мс", "сек", "мин"};
    private static final int ERROR = 0xFFFF9DAE;
    private boolean right = TapeMouse.right();
    private int unit = TapeMouse.unit();
    private EditBox amount;
    private int left, top, half, second, segment;
    private int value;
    private String preview, hint;

    VisionTapeMouseScreen() { super("TAPE MOUSE"); }

    @Override protected PanelLayout panelLayout() {
        int pw = Math.min(408, width - 16), ph = Math.min(242, height - 12);
        return new PanelLayout((width - pw) / 2, (height - ph) / 2, pw, ph);
    }

    @Override protected void build() {
        left = x + 16;
        top = layout.bodyTop();
        half = (w - 44) / 2;
        second = left + half + 12;
        segment = (half - 8) / 3;
        String previous = amount == null ? Integer.toString(TapeMouse.amount()) : amount.getValue();
        amount = new EditBox(font, left + 36, top + 72, half - 72, 12, Component.literal("Интервал между нажатиями"));
        amount.setBordered(false);
        amount.setValue(previous);
        amount.setResponder(text -> refresh());
        addRenderableWidget(amount);
        refresh();
    }

    private void refresh() {
        int n = 0;
        try { n = Integer.parseInt(amount.getValue().strip()); }
        catch (NumberFormatException ignored) { }
        value = n > 0 && n <= TapeInterval.MAX_AMOUNT ? n : 0;
        amount.setTextColor(value == 0 ? ERROR : VisionGuiTheme.WHITE);
        if (value == 0) {
            preview = "Введи целое число от 1 до " + TapeInterval.MAX_AMOUNT;
            hint = "Проверь интервал перед сохранением.";
            return;
        }
        long ms = TapeInterval.millis(value, unit);
        preview = (right ? "ПКМ" : "ЛКМ") + "   ·   " + value + " " + UNITS[unit] + " между нажатиями";
        hint = ms < 50 ? "Не чаще раза за тик игры (обычно 50 мс)."
            : "В меню и чате нажатия приостанавливаются.";
    }

    @Override protected String closeLabel() { return "Сохранить"; }
    @Override protected boolean highlightClose() { return value > 0; }

    private void chip(GuiGraphics g, int bx, int by, int bw, String label, boolean active, int mx, int my) {
        boolean hover = hit(mx, my, bx, by, bw, 24);
        motion.button(g, bx, by, bw, 24, active, hover);
        VisionFonts.centered(g, font, label, bx + bw / 2, by + 8,
            active || hover ? VisionGuiTheme.WHITE : VisionGuiTheme.MUTED);
    }

    @Override protected void draw(GuiGraphics g, int mx, int my, float delta) {
        int white = VisionGuiTheme.WHITE, muted = VisionGuiTheme.MUTED;
        VisionFonts.draw(g, font, "Кнопка мыши", left, top, white);
        chip(g, left, top + 14, half, "ЛКМ", !right, mx, my);
        chip(g, second, top + 14, half, "ПКМ", right, mx, my);

        VisionFonts.fit(g, font, "Интервал  ·  колесо ±1", left, top + 50, half, white);
        VisionFonts.fit(g, font, "Единица времени", second, top + 50, half, white);
        chip(g, left, top + 64, 24, "−", false, mx, my);
        chip(g, left + half - 24, top + 64, 24, "+", false, mx, my);
        int edge = value == 0 ? ERROR : amount.isFocused() ? VisionGuiTheme.accent() : VisionGuiTheme.BORDER;
        VisionGuiTheme.round(g, left + 30, top + 64, half - 60, 24, 5, edge);
        VisionGuiTheme.round(g, left + 31, top + 65, half - 62, 22, 4, VisionGuiTheme.RAIL);
        for (int i = 0; i < UNITS.length; i++)
            chip(g, second + i * (segment + 4), top + 64, segment, UNITS[i], unit == i, mx, my);

        int card = top + 98, height = layout.bodyBottom() - card;
        VisionGuiTheme.round(g, left, card, w - 32, height, 7, VisionGuiTheme.CARD);
        VisionFonts.fit(g, font, preview, left + 10, card + height / 2 - 11, w - 52,
            value == 0 ? ERROR : VisionGuiTheme.accent());
        VisionFonts.fit(g, font, hint, left + 10, card + height / 2 + 3, w - 52, muted);
        button(g, left, y + h - 29, 77, 20, "Отмена", false, mx, my);
    }

    private void step(int direction) {
        amount.setValue(Integer.toString(Math.clamp(value + direction, 1, TapeInterval.MAX_AMOUNT)));
    }

    private void save() {
        if (value == 0) {
            setFocused(amount);
            amount.setHighlightPos(0);
            return;
        }
        TapeMouse.configure(right, value, unit);
        onClose();
    }

    @Override protected boolean menuClicked(MouseButtonEvent event, boolean doubled) {
        if (event.button() == 0) {
            double mx = event.x(), my = event.y();
            if (hit(mx, my, x + w - 93, y + h - 29, 77, 20)) { save(); return true; }
            if (hit(mx, my, left, y + h - 29, 77, 20)) { onClose(); return true; }
            for (int i = 0; i < 2; i++) {
                if (hit(mx, my, i == 0 ? left : second, top + 14, half, 24)) {
                    right = i == 1;
                    refresh();
                    return true;
                }
            }
            for (int i = 0; i < UNITS.length; i++) {
                if (hit(mx, my, second + i * (segment + 4), top + 64, segment, 24)) {
                    unit = i;
                    refresh();
                    return true;
                }
            }
            if (hit(mx, my, left, top + 64, 24, 24)) { step(-1); return true; }
            if (hit(mx, my, left + half - 24, top + 64, 24, 24)) { step(1); return true; }
            if (hit(mx, my, left + 30, top + 64, half - 60, 24) && !amount.isFocused()) {
                setFocused(amount);
                amount.setCursorPosition(amount.getValue().length());
                amount.setHighlightPos(0);
                return true;
            }
        }
        return super.menuClicked(event, doubled);
    }

    @Override protected boolean menuScrolled(double mx, double my, double horizontal, double vertical) {
        if (vertical != 0 && hit(mx, my, left, top + 64, half, 24)) {
            step(vertical > 0 ? 1 : -1);
            return true;
        }
        return super.menuScrolled(mx, my, horizontal, vertical);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER) {
            save();
            return true;
        }
        return super.keyPressed(event);
    }
}
