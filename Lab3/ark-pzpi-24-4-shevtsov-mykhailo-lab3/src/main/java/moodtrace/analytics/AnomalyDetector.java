package moodtrace.analytics;

import java.util.ArrayList;
import java.util.List;
import moodtrace.episode.BaselineCalculator;

/** Незвичні дні: модифікована z-оцінка на основі медіани та MAD. */
public final class AnomalyDetector {
    public static final int MIN_POINTS = 10;
    private static final double SCALE = 0.6745;

    private AnomalyDetector() {}

    public record Anomaly(int index, double value, double zScore) {}

    public static List<Anomaly> detect(double[] values, double threshold) {
        List<Anomaly> result = new ArrayList<>();
        if (values.length < MIN_POINTS) {
            return result;
        }
        List<Double> list = new ArrayList<>();
        for (double v : values) {
            list.add(v);
        }
        double median = BaselineCalculator.median(list);
        double mad = BaselineCalculator.median(list.stream().map(v -> Math.abs(v - median)).toList());
        if (mad == 0) {
            return result; // більшість значень однакові: оцінка відхилення не визначена
        }
        for (int i = 0; i < values.length; i++) {
            double z = SCALE * (values[i] - median) / mad;
            if (Math.abs(z) > threshold) {
                result.add(new Anomaly(i, values[i], z));
            }
        }
        return result;
    }
}
