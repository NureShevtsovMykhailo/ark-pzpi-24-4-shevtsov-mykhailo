package moodtrace.stats;

import moodtrace.aggregation.DailyAggregate;

import java.time.LocalDate;

public final class StatsDtos {

    private StatsDtos() {}

    public record DailyStat(LocalDate day, Double selfScore, Double motion,
                            int qualityWindows, boolean validDay) {
        public static DailyStat of(DailyAggregate a) {
            return new DailyStat(a.getId().getDay(), a.getSelfScore(), a.getMotion(),
                    a.getQualityWindows(), a.isValidDay());
        }
    }

    /** status: OK | INSUFFICIENT_DATA | NO_VARIATION. */
    public record CorrelationResponse(String status, int validDays, int minRequiredDays, int missingDays,
                                      Double coefficient, Double ciLow, Double ciHigh, String note) {}
}
