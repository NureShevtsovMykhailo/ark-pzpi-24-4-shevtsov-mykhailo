package moodtrace.stats;

import org.apache.commons.math3.stat.correlation.SpearmansCorrelation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Random;

/** Коефіцієнт Спірмена (Apache Commons Math) та 95% довірчий інтервал (власний bootstrap). */
public final class CorrelationCalculator {

    public static final int RESAMPLES = 1000;

    private CorrelationCalculator() {}

    public record Result(double coefficient, Double ciLow, Double ciHigh) {}

    /** Порожній Optional, якщо один із рядів константний (коефіцієнт не визначений). */
    public static Optional<Result> spearman(double[] x, double[] y, int resamples, long seed) {
        double r = new SpearmansCorrelation().correlation(x, y);
        if (Double.isNaN(r)) {
            return Optional.empty();
        }
        int n = x.length;
        Random random = new Random(seed);
        double[] bx = new double[n];
        double[] by = new double[n];
        List<Double> values = new ArrayList<>();
        for (int k = 0; k < resamples; k++) {
            for (int i = 0; i < n; i++) {
                int j = random.nextInt(n);
                bx[i] = x[j];
                by[i] = y[j];
            }
            double b = new SpearmansCorrelation().correlation(bx, by);
            if (!Double.isNaN(b)) {
                values.add(b);
            }
        }
        if (values.size() < resamples / 2) {
            return Optional.of(new Result(r, null, null));
        }
        Collections.sort(values);
        int last = values.size() - 1;
        double low = values.get((int) Math.floor(0.025 * last));
        double high = values.get((int) Math.ceil(0.975 * last));
        return Optional.of(new Result(r, low, high));
    }
}
