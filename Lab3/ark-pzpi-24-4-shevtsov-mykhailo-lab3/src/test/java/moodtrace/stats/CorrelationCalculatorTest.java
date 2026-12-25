package moodtrace.stats;

import moodtrace.stats.CorrelationCalculator.Result;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CorrelationCalculatorTest {

    @Test
    void monotonicRelationGivesOne() {
        double[] x = new double[20];
        double[] y = new double[20];
        for (int i = 0; i < 20; i++) {
            x[i] = i;
            y[i] = i * i; // монотонна, але нелінійна: Спірмен = 1
        }
        Optional<Result> r = CorrelationCalculator.spearman(x, y, 200, 1L);
        assertTrue(r.isPresent());
        assertEquals(1.0, r.get().coefficient(), 1e-9);
        assertNotNull(r.get().ciLow());
        assertTrue(r.get().ciLow() > 0.9);
    }

    @Test
    void reversedRelationGivesMinusOne() {
        double[] x = new double[15];
        double[] y = new double[15];
        for (int i = 0; i < 15; i++) {
            x[i] = i;
            y[i] = 100 - i;
        }
        assertEquals(-1.0, CorrelationCalculator.spearman(x, y, 100, 1L).get().coefficient(), 1e-9);
    }

    @Test
    void constantSeriesHasNoCoefficient() {
        double[] x = new double[15];
        double[] y = new double[15];
        for (int i = 0; i < 15; i++) {
            x[i] = 5;
            y[i] = i;
        }
        assertTrue(CorrelationCalculator.spearman(x, y, 100, 1L).isEmpty());
    }

    @Test
    void sameSeedGivesSameInterval() {
        double[] x = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15};
        double[] y = {2, 1, 4, 3, 6, 5, 8, 7, 10, 9, 12, 11, 14, 13, 15};
        Result a = CorrelationCalculator.spearman(x, y, 300, 7L).get();
        Result b = CorrelationCalculator.spearman(x, y, 300, 7L).get();
        assertEquals(a.ciLow(), b.ciLow());
        assertEquals(a.ciHigh(), b.ciHigh());
        assertTrue(a.ciLow() <= a.coefficient() && a.coefficient() <= a.ciHigh() + 1e-9);
    }
}
