package com.visionmod;

import java.util.Properties;

/** Only the selected action and period persist. Starting a new session never arms clicks. */
record TapeInterval(boolean right, int amount, int unit) {
    static final int MAX_AMOUNT = 999_999;
    static final TapeInterval DEFAULT = new TapeInterval(false, 500, 0);

    TapeInterval {
        if (amount < 1 || amount > MAX_AMOUNT || unit < 0 || unit > 2)
            throw new IllegalArgumentException("Invalid Tape Mouse interval");
    }

    static long millis(int amount, int unit) {
        return amount * switch (unit) {
            case 0 -> 1L;
            case 1 -> 1_000L;
            case 2 -> 60_000L;
            default -> throw new IllegalArgumentException("Invalid Tape Mouse unit");
        };
    }

    String label() {
        return (right ? "ПКМ" : "ЛКМ") + " · " + amount + switch (unit) {
            case 0 -> " мс";
            case 1 -> " сек";
            default -> " мин";
        };
    }

    static TapeInterval read(Properties data) {
        try {
            return new TapeInterval(Boolean.parseBoolean(data.getProperty("tapeRight", "false")),
                Integer.parseInt(data.getProperty("tapeAmount", "500")),
                Integer.parseInt(data.getProperty("tapeUnit", "0")));
        } catch (IllegalArgumentException invalid) {
            return DEFAULT;
        }
    }

    void write(Properties data) {
        data.setProperty("tapeRight", Boolean.toString(right));
        data.setProperty("tapeAmount", Integer.toString(amount));
        data.setProperty("tapeUnit", Integer.toString(unit));
    }

    /** Polled once per client tick against a monotonic clock. Keep fractional-tick
     * remainders for regular ticks, but drop missed clicks after a stall. */
    static final class Timer {
        private final long period;
        private long next;
        private boolean running;

        Timer(TapeInterval interval) {
            period = millis(interval.amount(), interval.unit()) * 1_000_000L;
        }

        void reset() { running = false; }

        boolean due(long now) {
            if (!running) {
                running = true;
                next = now + period;
                return false;
            }
            long late = now - next;
            if (late < 0) return false;
            next = (late >= period || late > 50_000_000L ? now : next) + period;
            return true;
        }
    }
}
