package com.visionmod;

import java.util.Properties;

public final class TapeIntervalTest {
    private static final long MS = 1_000_000L;

    public static void main(String[] args) {
        for (int unit = 0; unit <= 2; unit++) {
            for (int n : new int[]{1, 2, 75, 1000, TapeInterval.MAX_AMOUNT}) {
                long expected = n * new long[]{1, 1000, 60_000}[unit];
                assert TapeInterval.millis(n, unit) == expected;
                var interval = new TapeInterval(unit != 1, n, unit);
                var timer = new TapeInterval.Timer(interval);
                long start = Long.MAX_VALUE - 231 * MS;
                long end = start + expected * MS;
                assert !timer.due(start) && !timer.due(end-1) : "Early click";
                assert timer.due(end) && !timer.due(end) : "Missing or duplicate click";
                assert timer.due(end + expected * MS) : "Repeat failed";
                var data = new Properties();
                interval.write(data);
                assert data.size() == 3 && TapeInterval.read(data).equals(interval);
            }
        }

        // 75 ms on a 50 ms tick must alternate one and two ticks, not round up every time.
        var timer = new TapeInterval.Timer(new TapeInterval(true, 75, 0));
        int count = 0;
        for (int i = 0; i <= 1500; i++) {
            if (timer.due(i * 50 * MS)) count++;
            assert count == i * 50 / 75 : "Drift on tick " + i;
        }
        timer.reset();
        assert !timer.due(101_000 * MS);
        assert !timer.due(101_074 * MS);
        assert timer.due(101_075 * MS) : "Pause did not start a full new interval";
        assert timer.due(140_000 * MS);
        assert !timer.due(140_001 * MS) && !timer.due(140_074 * MS) : "Stall triggered a burst";
        assert timer.due(140_075 * MS);

        var data = new Properties();
        assert TapeInterval.read(data).equals(TapeInterval.DEFAULT);
        data.setProperty("tapeRight", "true");
        for (String invalid : new String[]{"", "0", "-1", "x", "1000000", "99999999999"}) {
            data.setProperty("tapeAmount", invalid);
            assert TapeInterval.read(data).equals(TapeInterval.DEFAULT) : "Invalid timing";
        }
        data.setProperty("tapeAmount", "1");
        data.setProperty("tapeUnit", "3");
        assert TapeInterval.read(data).equals(TapeInterval.DEFAULT) : "Invalid unit";
        System.out.println("PASS: Tape Mouse units, interval boundaries, overflow, pause, lag, 1500 ticks and configuration");
    }
}
