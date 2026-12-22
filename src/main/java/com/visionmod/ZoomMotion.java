package com.visionmod;

/** One hold of Zoom. Input changes the target, elapsed time changes the displayed FOV. */
final class ZoomMotion {
    private static final double MAX = Math.log(16.0);
    private static final double STEP = Math.log(1.20);
    private static final double RESPONSE = 40.0;

    private boolean held;
    private double position, target, velocity;
    private long lastNanos;
    private float factor = 1f;

    float factor() { return factor; }
    boolean held() { return held; }

    void reset() {
        held = false;
        position = target = velocity = 0;
        factor = 1f;
        lastNanos = 0;
    }

    void update(long now, boolean down, float preset, double scroll) {
        if (!down && !held && factor == 1f) return;
        // Advance the previous target up to the input event. New wheel events
        // never restart a tween, even on high-resolution touchpads.
        if (position != target && now > lastNanos) advance((now - lastNanos) * 1e-9);
        lastNanos = now;
        double next = target;
        if (down != held) {
            held = down;
            next = down ? -Math.log(preset) : 0;
        }
        if (down && Double.isFinite(scroll)) next += scroll * STEP;
        target = Math.clamp(next, 0, MAX);
        if ((target - position) * velocity <= 0) velocity = 0;
    }

    private void advance(double dt) {
        // Exact critically damped response in log magnification. Every notch
        // has the same relative effect, independent of the frame rate.
        double offset = position - target;
        double slope = velocity + RESPONSE * offset;
        double decay = Math.exp(-RESPONSE * dt);
        double remaining = (offset + slope * dt) * decay;
        if (Math.abs(remaining) < .0001 || remaining * offset <= 0) {
            position = target;
            velocity = 0;
        } else {
            position = target + remaining;
            velocity = (velocity - RESPONSE * slope * dt) * decay;
        }
        factor = (float) Math.exp(-position);
    }
}
