package moodtrace.analytics;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Зв'язок тегів із самооцінкою: різниця середніх та розмір ефекту δ Кліффа. */
public final class TagImpactCalculator {
    private TagImpactCalculator() {}

    public record Sample(double score, Set<String> tags) {}

    public record TagImpact(String tag, int with, int without, double meanWith, double meanWithout,
                            double difference, double cliffsDelta, String effect) {}

    public static List<TagImpact> analyze(List<Sample> samples, int minGroup) {
        Set<String> tags = new TreeSet<>();
        samples.forEach(s -> tags.addAll(s.tags()));
        List<TagImpact> result = new ArrayList<>();
        for (String tag : tags) {
            List<Double> with = samples.stream().filter(s -> s.tags().contains(tag))
                    .map(Sample::score).toList();
            List<Double> without = samples.stream().filter(s -> !s.tags().contains(tag))
                    .map(Sample::score).toList();
            if (with.size() < minGroup || without.size() < minGroup) {
                continue;
            }
            double a = mean(with);
            double b = mean(without);
            double delta = cliffsDelta(with, without);
            result.add(new TagImpact(tag, with.size(), without.size(), a, b, a - b, delta, label(delta)));
        }
        result.sort(Comparator.comparingDouble((TagImpact t) -> Math.abs(t.cliffsDelta())).reversed());
        return result;
    }

    public static double cliffsDelta(List<Double> a, List<Double> b) {
        long sum = 0;
        for (double x : a) {
            for (double y : b) {
                sum += (long) Math.signum(x - y);
            }
        }
        return (double) sum / ((long) a.size() * b.size());
    }

    private static String label(double delta) {
        double d = Math.abs(delta);
        return d < 0.147 ? "NEGLIGIBLE" : d < 0.33 ? "SMALL" : d < 0.474 ? "MEDIUM" : "LARGE";
    }

    private static double mean(List<Double> v) {
        return v.stream().mapToDouble(Double::doubleValue).average().orElse(0);
    }
}
