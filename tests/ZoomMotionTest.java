package com.visionmod;

public final class ZoomMotionTest {
    private static final long MS = 1_000_000L;

    private static void close(double actual, double expected) {
        assert Math.abs(actual - expected) < 1e-6 : actual + " vs " + expected;
    }

    private static float at100ms(int frames) {
        var zoom = new ZoomMotion();
        zoom.update(0, true, .35f, 0);
        for (int i = 1; i <= frames; i++) {
            float before = zoom.factor();
            zoom.update(100 * MS * i / frames, true, .35f, 0);
            assert zoom.factor() < before && zoom.factor() > .35f;
        }
        return zoom.factor();
    }

    public static void main(String[] args) {
        for (int fps : new int[]{30, 60, 120, 240}) close(at100ms(fps / 10), at100ms(1));
        for (float base : new float[]{.2f, .35f, .5f}) {
            var zoom = new ZoomMotion();
            zoom.update(0, false, base, 1);
            assert !zoom.held() && zoom.factor() == 1;
            zoom.update(MS, true, base, 0);
            assert zoom.held() && zoom.factor() == 1;
            zoom.update(500 * MS, true, base, 0);
            close(zoom.factor(), base);
            // Fractional deltas form a full notch without changing the saved preset.
            for (int i = 0; i < 8; i++) zoom.update((501 + i) * MS, true, base, .125);
            assert zoom.factor() < base && zoom.factor() > base / 1.2;
            zoom.update(1000 * MS, true, base, -1);
            close(zoom.factor(), base / 1.2);
            zoom.update(1500 * MS, true, base, 1000);
            close(zoom.factor(), base);
            zoom.update(2000 * MS, true, base, Double.NaN);
            close(zoom.factor(), 1.0 / 16);
            zoom.update(2001 * MS, true, base, -1000);
            zoom.update(2500 * MS, true, base, 0);
            assert zoom.held() && zoom.factor() == 1;

            zoom.update(2501 * MS, true, base, 12);
            zoom.update(2550 * MS, false, base, 0);
            assert !zoom.held() && zoom.factor() < 1;
            for (int t = 2551; t <= 3000; t++) {
                float before = zoom.factor();
                zoom.update(t * MS, false, base, 0);
                assert zoom.factor() >= before && zoom.factor() <= 1;
            }
            close(zoom.factor(), 1);
            zoom.update(3100 * MS, true, base, 1);
            zoom.update(3500 * MS, true, base, 0);
            close(zoom.factor(), base / 1.2);
            zoom.reset();
            assert !zoom.held() && zoom.factor() == 1;
        }
        System.out.println("PASS: wheel zoom, 30–240 FPS, fractional input, reversal, limits, release and new hold");
    }
}
