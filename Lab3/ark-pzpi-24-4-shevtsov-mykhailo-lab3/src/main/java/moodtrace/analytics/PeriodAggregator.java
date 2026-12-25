package moodtrace.analytics;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Тижневі агрегати (перший день тижня залежить від локалі) та серія днів поспіль із записами. */
public final class PeriodAggregator {
    private PeriodAggregator() {}

    public record Day(LocalDate day, Double selfScore, Double motion, boolean validDay) {}

    public record Week(LocalDate weekStart, int scoredDays, Double meanSelfScore,
                       int validDays, Double meanMotion) {}

    /** uk — понеділок, en_US — неділя. */
    public static DayOfWeek firstDayOfWeek(Locale locale) {
        return "US".equals(locale.getCountry()) ? DayOfWeek.SUNDAY : DayOfWeek.MONDAY;
    }

    public static List<Week> weekly(List<Day> days, DayOfWeek first) {
        Map<LocalDate, List<Day>> groups = new TreeMap<>();
        for (Day d : days) {
            groups.computeIfAbsent(d.day().with(TemporalAdjusters.previousOrSame(first)),
                    k -> new ArrayList<>()).add(d);
        }
        List<Week> result = new ArrayList<>();
        groups.forEach((start, list) -> {
            List<Double> scores = list.stream().filter(d -> d.selfScore() != null)
                    .map(Day::selfScore).toList();
            List<Double> motion = list.stream().filter(d -> d.validDay() && d.motion() != null)
                    .map(Day::motion).toList();
            int valid = (int) list.stream().filter(Day::validDay).count();
            result.add(new Week(start, scores.size(), mean(scores), valid, mean(motion)));
        });
        return result;
    }

    /** Кількість днів поспіль із записом, що закінчується сьогодні або вчора. */
    public static int currentStreak(java.util.Set<LocalDate> daysWithEntries, LocalDate today) {
        LocalDate d = daysWithEntries.contains(today) ? today : today.minusDays(1);
        int streak = 0;
        while (daysWithEntries.contains(d)) {
            streak++;
            d = d.minusDays(1);
        }
        return streak;
    }

    private static Double mean(List<Double> v) {
        return v.isEmpty() ? null : v.stream().mapToDouble(Double::doubleValue).average().orElseThrow();
    }
}
