package moodtrace.aggregation;

import moodtrace.aggregation.WindowMath.PacketSlice;
import moodtrace.aggregation.WindowMath.Result;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WindowMathTest {

    /** Пакет: 250 відліків прискорення (спокій, 1 g), 10 прапорців контакту, 10 значень пульсу. */
    private static PacketSlice packet(long startMs, int contact, int hr) {
        float[] accel = new float[750];
        for (int i = 0; i < 250; i++) {
            accel[3 * i + 2] = (i % 2 == 0) ? 1.0f : 1.02f; // трохи «шуму» для ненульового відхилення
        }
        byte[] c = new byte[10];
        int[] h = new int[10];
        for (int i = 0; i < 10; i++) {
            c[i] = (byte) contact;
            h[i] = hr;
        }
        return new PacketSlice(startMs, accel, c, h);
    }

    @Test
    void magnitudeOfRestingAccelerometerIsOneG() {
        assertEquals(1.0, WindowMath.magnitude(0, 0, 1), 1e-9);
        assertEquals(Math.sqrt(3), WindowMath.magnitude(1, 1, 1), 1e-9);
    }

    @Test
    void stdDevNeedsAtLeastTwoValues() {
        assertNull(WindowMath.stdDev(List.of(1.0)));
        assertEquals(Math.sqrt(2), WindowMath.stdDev(List.of(1.0, 3.0)), 1e-9);
    }

    @Test
    void contactQualityAndPulseFollowTheFormulas() {
        Result r = WindowMath.compute(List.of(1.0, 1.0, 1.1), 50, 60, List.of(0, 70, 80));
        assertEquals(50 / 60.0, r.contactQuality(), 1e-9);
        assertTrue(r.quality());
        assertEquals(75.0, r.avgHr(), 1e-9); // нулі не враховуються
    }

    @Test
    void windowBelowThresholdIsNotQuality() {
        Result r = WindowMath.compute(List.of(1.0, 1.0), 35, 60, List.of());
        assertEquals(35 / 60.0, r.contactQuality(), 1e-9);
        assertFalse(r.quality()); // 0,583 < 0,6
        assertNull(r.avgHr());
    }

    @Test
    void incompleteMinuteIsNeverQuality() {
        // лише 10 прапорців, усі «1»: ділимо на очікувані 60
        Result r = WindowMath.compute(List.of(1.0, 1.1), 10, 10, List.of(70));
        assertFalse(r.quality());
    }

    @Test
    void computeMinuteUsesOnlySamplesInsideTheMinute() {
        // пакет 55..65 с: у хвилину [0, 60) потрапляє лише перша половина
        Result r = WindowMath.computeMinute(0, List.of(packet(55_000, 1, 70)));
        assertNotNull(r);
        assertFalse(r.quality()); // 5 прапорців із 60
        assertEquals(5 / 60.0, r.contactQuality(), 1e-9);
    }

    @Test
    void fullMinuteOfSixPacketsIsQuality() {
        List<PacketSlice> packets = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            packets.add(packet(i * 10_000L, 1, 72));
        }
        Result r = WindowMath.computeMinute(0, packets);
        assertNotNull(r);
        assertTrue(r.quality());
        assertEquals(1.0, r.contactQuality(), 1e-9);
        assertEquals(72.0, r.avgHr(), 1e-9);
        assertNotNull(r.motion());
        assertTrue(r.motion() > 0 && r.motion() < 0.05);
    }

    @Test
    void emptyMinuteGivesNull() {
        assertNull(WindowMath.computeMinute(0, List.of(packet(120_000, 1, 70))));
    }

    @Test
    void floorMinuteHandlesBoundaries() {
        assertEquals(60_000L, WindowMath.floorMinute(60_000L));
        assertEquals(60_000L, WindowMath.floorMinute(119_999L));
        assertEquals(0L, WindowMath.floorMinute(59_999L));
    }
}
