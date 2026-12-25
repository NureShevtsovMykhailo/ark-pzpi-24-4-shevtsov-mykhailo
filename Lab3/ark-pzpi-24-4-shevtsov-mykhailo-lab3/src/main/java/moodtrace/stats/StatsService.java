package moodtrace.stats;

import moodtrace.admin.SystemSettingKey;
import moodtrace.admin.SystemSettingsService;
import lombok.RequiredArgsConstructor;
import moodtrace.aggregation.DailyAggregate;
import moodtrace.aggregation.DailyAggregateRepository;
import moodtrace.common.ApiException;
import moodtrace.consent.ConsentService;
import moodtrace.consent.ConsentType;
import moodtrace.privacy.AccessLogService;
import moodtrace.settings.SettingsService;
import moodtrace.stats.StatsDtos.CorrelationResponse;
import moodtrace.stats.StatsDtos.DailyStat;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class StatsService {

    static final long BOOTSTRAP_SEED = 20260101L;
    private static final String NOTE = "Це статистичний зв'язок, не причина.";

    private final DailyAggregateRepository daily;
    private final ConsentService consents;
    private final SettingsService settings;
    private final AccessLogService accessLog;
    private final SystemSettingsService systemSettings;

    /** Денні самооцінки та рух з позначкою придатності дня; за замовчуванням останні 30 днів. */
    @Transactional(readOnly = true)
    public List<DailyStat> daily(UUID userId, LocalDate from, LocalDate to) {
        LocalDate end = to != null ? to : LocalDate.now(settings.zone(userId));
        LocalDate start = from != null ? from : end.minusDays(30);
        if (start.isAfter(end)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "'from' must not be after 'to'");
        }
        if (start.plusDays(366).isBefore(end)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Range must not exceed 366 days");
        }
        return daily.findByIdUserIdAndIdDayBetweenOrderByIdDay(userId, start, end).stream()
                .map(DailyStat::of)
                .toList();
    }

    @Transactional
    public CorrelationResponse correlation(UUID userId) {
        consents.require(userId, ConsentType.DIARY);
        consents.require(userId, ConsentType.MOTION);

        List<DailyAggregate> valid = daily.findByIdUserIdOrderByIdDay(userId).stream()
                .filter(a -> a.isValidDay() && a.getSelfScore() != null && a.getMotion() != null)
                .toList();
        accessLog.log(userId, "CORRELATION_VIEWED");

        int n = valid.size();
        int minDays = systemSettings.get(SystemSettingKey.CORRELATION_MIN_DAYS);
        if (n < minDays) {
            return new CorrelationResponse("INSUFFICIENT_DATA", n, minDays, minDays - n,
                    null, null, null, "Потрібно ще " + (minDays - n) + " придатних днів.");
        }
        double[] self = valid.stream().mapToDouble(DailyAggregate::getSelfScore).toArray();
        double[] motion = valid.stream().mapToDouble(DailyAggregate::getMotion).toArray();

        Optional<CorrelationCalculator.Result> r = CorrelationCalculator.spearman(
                self, motion, CorrelationCalculator.RESAMPLES, BOOTSTRAP_SEED);
        if (r.isEmpty()) {
            return new CorrelationResponse("NO_VARIATION", n, minDays, 0, null, null, null,
                    "Самооцінка або рух не змінювались, коефіцієнт не визначений.");
        }
        CorrelationCalculator.Result res = r.get();
        return new CorrelationResponse("OK", n, minDays, 0,
                res.coefficient(), res.ciLow(), res.ciHigh(), NOTE);
    }
}
