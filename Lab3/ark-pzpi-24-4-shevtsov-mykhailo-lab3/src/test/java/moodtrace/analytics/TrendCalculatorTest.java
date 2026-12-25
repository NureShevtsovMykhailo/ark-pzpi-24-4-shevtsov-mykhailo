package moodtrace.analytics;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class TrendCalculatorTest {
    private static final long[] X = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10};

    @Test
    void detectsRisingTrendAndSlope() {
        double[] y = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10};
        var t = TrendCalculator.trend(X, y);
        assertEquals(TrendCalculator.Direction.RISING, t.direction());
        assertEquals(1.0, t.slopePerDay(), 1e-9);
        assertTrue(t.pValue() < 0.001);
    }

    @Test
    void constantSeriesIsStable() {
        double[] y = {5, 5, 5, 5, 5, 5, 5, 5, 5, 5};
        var t = TrendCalculator.trend(X, y);
        assertEquals(TrendCalculator.Direction.STABLE, t.direction());
        assertEquals(1.0, t.pValue(), 1e-9);
    }

    @Test
    void shortSeriesIsInsufficient() {
        var t = TrendCalculator.trend(new long[]{1, 2}, new double[]{3, 4});
        assertEquals(TrendCalculator.Direction.INSUFFICIENT_DATA, t.direction());
    }

    @Test
    void movingAverageRespectsCalendarGaps() {
        List<Double> ma = TrendCalculator.movingAverage(
                new long[]{1, 2, 10}, new double[]{2, 4, 8}, 7);
        assertEquals(List.of(2.0, 3.0, 8.0), ma);
    }
}
