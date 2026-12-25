package moodtrace.episode;

import moodtrace.episode.EpisodeDetector.Point;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BaselineCalculatorTest {

    private static final Instant D0 = Instant.parse("2026-01-01T10:00:00Z");

    private static List<Point> days(int days, double hr, double motion) {
        List<Point> pts = new ArrayList<>();
        for (int d = 0; d < days; d++) {
            for (int m = 0; m < 5; m++) {
                pts.add(new Point(D0.plus(d, ChronoUnit.DAYS).plus(m, ChronoUnit.MINUTES), motion, hr, true));
            }
        }
        return pts;
    }

    @Test
    void needsAtLeastThreeDaysOfRestData() {
        assertTrue(BaselineCalculator.baseline(days(2, 65, 0.01), ZoneOffset.UTC).isEmpty());
        assertTrue(BaselineCalculator.baseline(days(3, 65, 0.01), ZoneOffset.UTC).isPresent());
    }

    @Test
    void windowsWithMovementDoNotCount() {
        assertTrue(BaselineCalculator.baseline(days(5, 65, 0.30), ZoneOffset.UTC).isEmpty());
    }

    @Test
    void baselineIsTheMedianOfRestingPulse() {
        List<Point> pts = days(3, 60, 0.01);
        pts.add(new Point(D0.plus(10, ChronoUnit.MINUTES), 0.01, 120.0, true)); // викид не зсуває медіану
        OptionalDouble b = BaselineCalculator.baseline(pts, ZoneOffset.UTC);
        assertEquals(60.0, b.getAsDouble(), 1e-9);
    }

    @Test
    void medianOfEvenAndOddLists() {
        assertEquals(2.0, BaselineCalculator.median(List.of(3.0, 1.0, 2.0)), 1e-9);
        assertEquals(2.5, BaselineCalculator.median(List.of(4.0, 1.0, 2.0, 3.0)), 1e-9);
        assertTrue(Double.isNaN(BaselineCalculator.median(List.of())));
    }
}
