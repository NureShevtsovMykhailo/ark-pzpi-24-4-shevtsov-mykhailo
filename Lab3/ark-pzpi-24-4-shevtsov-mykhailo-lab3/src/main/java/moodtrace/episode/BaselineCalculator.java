package moodtrace.episode;

import moodtrace.episode.EpisodeDetector.Point;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalDouble;
import java.util.Set;

/** Базовий пульс у спокої: медіана за 7 днів, потрібно не менше 3 днів даних. */
public final class BaselineCalculator {

    public static final int MIN_DAYS = 3;

    private BaselineCalculator() {}

    public static OptionalDouble baseline(List<Point> points, ZoneId zone) {
        List<Double> hrs = new ArrayList<>();
        Set<LocalDate> days = new HashSet<>();
        for (Point p : points) {
            if (EpisodeDetector.isResting(p)) {
                hrs.add(p.avgHr());
                days.add(p.start().atZone(zone).toLocalDate());
            }
        }
        if (days.size() < MIN_DAYS) {
            return OptionalDouble.empty();
        }
        return OptionalDouble.of(median(hrs));
    }

    public static double median(List<Double> values) {
        if (values.isEmpty()) {
            return Double.NaN;
        }
        List<Double> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        int n = sorted.size();
        return n % 2 == 1 ? sorted.get(n / 2) : (sorted.get(n / 2 - 1) + sorted.get(n / 2)) / 2.0;
    }
}
