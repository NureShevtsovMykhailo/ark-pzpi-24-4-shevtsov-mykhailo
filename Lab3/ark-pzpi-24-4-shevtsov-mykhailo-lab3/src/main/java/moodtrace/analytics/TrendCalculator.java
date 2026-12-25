package moodtrace.analytics;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.commons.math3.special.Erf;

/** Тренд самооцінки: ковзне середнє, нахил Тейла–Сена та критерій Манна–Кендалла. */
public final class TrendCalculator {
    public static final int MIN_POINTS = 8;
    private static final double ALPHA = 0.05;

    private TrendCalculator() {}

    public enum Direction { RISING, FALLING, STABLE, INSUFFICIENT_DATA }

    public record Trend(Direction direction, Double slopePerDay, Double pValue) {}

    /** x — номери днів (можуть мати пропуски), y — значення; x строго зростає. */
    public static Trend trend(long[] x, double[] y) {
        if (x.length != y.length) {
            throw new IllegalArgumentException("x and y must have equal length");
        }
        int n = y.length;
        if (n < MIN_POINTS) {
            return new Trend(Direction.INSUFFICIENT_DATA, null, null);
        }
        double[] slopes = new double[n * (n - 1) / 2];
        int k = 0;
        long s = 0;
        for (int i = 0; i < n - 1; i++) {
            for (int j = i + 1; j < n; j++) {
                slopes[k++] = (y[j] - y[i]) / (x[j] - x[i]);
                s += (long) Math.signum(y[j] - y[i]);
            }
        }
        Arrays.sort(slopes);
        double slope = k % 2 == 1 ? slopes[k / 2] : (slopes[k / 2 - 1] + slopes[k / 2]) / 2.0;
        double p = pValue(y, s);
        Direction direction = p >= ALPHA ? Direction.STABLE
                : s > 0 ? Direction.RISING : Direction.FALLING;
        return new Trend(direction, slope, p);
    }

    /** Двобічне p-значення (нормальне наближення з поправками на зв'язки та неперервність). */
    private static double pValue(double[] y, long s) {
        int n = y.length;
        Map<Double, Integer> ties = new HashMap<>();
        for (double v : y) {
            ties.merge(v, 1, Integer::sum);
        }
        double variance = n * (n - 1.0) * (2 * n + 5);
        for (int t : ties.values()) {
            variance -= t * (t - 1.0) * (2 * t + 5);
        }
        variance /= 18.0;
        if (variance <= 0 || s == 0) {
            return 1.0;
        }
        double z = (Math.abs(s) - 1) / Math.sqrt(variance);
        return Erf.erfc(z / Math.sqrt(2));
    }

    /** Ковзне середнє за календарне вікно: для дня x[i] враховуються дні (x[i]-window, x[i]]. */
    public static List<Double> movingAverage(long[] x, double[] y, int window) {
        if (window < 1) {
            throw new IllegalArgumentException("window must be positive");
        }
        List<Double> result = new ArrayList<>(y.length);
        int start = 0;
        double sum = 0;
        for (int i = 0; i < y.length; i++) {
            sum += y[i];
            while (x[start] <= x[i] - window) {
                sum -= y[start++];
            }
            result.add(sum / (i - start + 1));
        }
        return result;
    }
}
