package com.visionmod;

/** Only the Vision menu is transformed. Keep layout, pagination and Minecraft GUI scale intact. */
record MenuScale(int percent) {
    static final int MIN = 65, MAX = 100, STEP = 5;
    static final MenuScale DEFAULT = new MenuScale(MAX);

    MenuScale {
        percent = Math.clamp(percent, MIN, MAX);
        percent = Math.round(percent / (float) STEP) * STEP;
    }

    static MenuScale parse(String text) {
        try { return new MenuScale(Integer.parseInt(text)); }
        catch (NumberFormatException ignored) { return DEFAULT; }
    }

    MenuScale step(int direction) {
        return direction == 0 ? DEFAULT : new MenuScale(percent + Integer.signum(direction) * STEP);
    }

    float factor() { return percent / 100f; }

    /** Invert scaling around the centre of either screen axis, retaining subpixel positions. */
    double local(double cursor, int span) {
        return percent == MAX ? cursor : span * .5 + (cursor - span * .5) * 100 / percent;
    }
}
