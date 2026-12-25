package moodtrace.analytics;

import static org.junit.jupiter.api.Assertions.*;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AnalyticsMathTest {
    @Test
    void findsOutlierByRobustZScore() {
        double[] values = {6, 7, 6, 7, 6, 7, 6, 7, 6, 1};
        var found = AnomalyDetector.detect(values, 3.5);
        assertEquals(1, found.size());
        assertEquals(9, found.get(0).index());
        assertTrue(found.get(0).zScore() < -3.5);
    }

    @Test
    void tagImpactNeedsBothGroups() {
        List<TagImpactCalculator.Sample> samples = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            samples.add(new TagImpactCalculator.Sample(8, Set.of("sport", "rare")));
            samples.add(new TagImpactCalculator.Sample(4, Set.of()));
        }
        var result = TagImpactCalculator.analyze(samples, 5);
        assertEquals(2, result.size());
        assertEquals(1.0, result.get(0).cliffsDelta(), 1e-9);
        assertEquals(4.0, result.get(0).difference(), 1e-9);
        assertTrue(TagImpactCalculator.analyze(samples, 6).isEmpty());
    }

    @Test
    void weekStartDependsOnLocale() {
        var days = List.of(new PeriodAggregator.Day(LocalDate.of(2026, 12, 20), 6.0, null, false));
        DayOfWeek ua = PeriodAggregator.firstDayOfWeek(Locale.forLanguageTag("uk-UA"));
        DayOfWeek us = PeriodAggregator.firstDayOfWeek(Locale.US);
        assertEquals(LocalDate.of(2026, 12, 14), PeriodAggregator.weekly(days, ua).get(0).weekStart());
        assertEquals(LocalDate.of(2026, 12, 20), PeriodAggregator.weekly(days, us).get(0).weekStart());
    }

    @Test
    void streakMayEndYesterday() {
        LocalDate today = LocalDate.of(2026, 12, 24);
        assertEquals(2, PeriodAggregator.currentStreak(
                Set.of(today.minusDays(1), today.minusDays(2), today.minusDays(4)), today));
    }
}
