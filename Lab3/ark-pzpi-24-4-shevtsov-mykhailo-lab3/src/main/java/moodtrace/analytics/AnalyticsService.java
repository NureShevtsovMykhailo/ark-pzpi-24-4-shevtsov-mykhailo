package moodtrace.analytics;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import moodtrace.admin.SystemSettingKey;
import moodtrace.admin.SystemSettingsService;
import moodtrace.aggregation.DailyAggregate;
import moodtrace.aggregation.DailyAggregateRepository;
import moodtrace.common.ApiException;
import moodtrace.consent.ConsentService;
import moodtrace.consent.ConsentType;
import moodtrace.diary.DiaryEntry;
import moodtrace.diary.DiaryEntryRepository;
import moodtrace.diary.Tag;
import moodtrace.privacy.AccessLogService;
import moodtrace.settings.SettingsService;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Аналітика власних даних користувача. Потрібна згода DIARY. */
@Service
@RequiredArgsConstructor
public class AnalyticsService {
    public record Point(LocalDate day, double selfScore, double movingAverage) {}
    public record TrendResponse(TrendCalculator.Direction direction, Double slopePerWeek, Double pValue,
                                int days, int currentStreak, List<Point> points, String note) {}
    public record WeeklyResponse(List<PeriodAggregator.Week> weeks, String note) {}
    public record TagResponse(List<TagImpactCalculator.TagImpact> tags, int minGroup, String note) {}
    public record UnusualDay(LocalDate day, double selfScore, double zScore) {}
    public record AnomalyResponse(List<UnusualDay> days, double threshold, String note) {}

    private final DailyAggregateRepository daily;
    private final DiaryEntryRepository diary;
    private final ConsentService consents;
    private final SettingsService userSettings;
    private final SystemSettingsService settings;
    private final AccessLogService accessLog;
    private final MessageSource messages;

    private record Range(LocalDate from, LocalDate to) {}

    @Transactional
    public TrendResponse trend(UUID userId, LocalDate from, LocalDate to, Locale locale) {
        Range r = open(userId, from, to);
        List<DailyAggregate> days = scored(userId, r);
        long[] x = days.stream().mapToLong(a -> a.getId().getDay().toEpochDay()).toArray();
        double[] y = days.stream().mapToDouble(DailyAggregate::getSelfScore).toArray();
        TrendCalculator.Trend t = TrendCalculator.trend(x, y);
        List<Double> ma = TrendCalculator.movingAverage(x, y,
                settings.get(SystemSettingKey.MOVING_AVERAGE_DAYS));
        List<Point> points = new ArrayList<>();
        for (int i = 0; i < y.length; i++) {
            points.add(new Point(days.get(i).getId().getDay(), y[i], ma.get(i)));
        }
        Set<LocalDate> withEntries = entries(userId, r).stream()
                .map(DiaryEntry::getEntryDate).collect(Collectors.toSet());
        int streak = PeriodAggregator.currentStreak(withEntries, LocalDate.now(userSettings.zone(userId)));
        return new TrendResponse(t.direction(),
                t.slopePerDay() == null ? null : t.slopePerDay() * 7, t.pValue(),
                y.length, streak, points, message("trend." + t.direction(), locale));
    }

    @Transactional
    public WeeklyResponse weekly(UUID userId, LocalDate from, LocalDate to, Locale locale) {
        Range r = open(userId, from, to);
        boolean motion = consents.isGranted(userId, ConsentType.MOTION);
        List<PeriodAggregator.Day> days = daily
                .findByIdUserIdAndIdDayBetweenOrderByIdDay(userId, r.from(), r.to()).stream()
                .map(a -> new PeriodAggregator.Day(a.getId().getDay(), a.getSelfScore(),
                        motion ? a.getMotion() : null, motion && a.isValidDay()))
                .toList();
        return new WeeklyResponse(PeriodAggregator.weekly(days, PeriodAggregator.firstDayOfWeek(locale)),
                message("disclaimer", locale));
    }

    @Transactional
    public TagResponse tags(UUID userId, LocalDate from, LocalDate to, Locale locale) {
        Range r = open(userId, from, to);
        int minGroup = settings.get(SystemSettingKey.TAG_MIN_GROUP);
        List<TagImpactCalculator.Sample> samples = entries(userId, r).stream()
                .map(e -> new TagImpactCalculator.Sample(e.getScore(),
                        e.getTags().stream().map(Tag::getName).collect(Collectors.toSet())))
                .toList();
        List<TagImpactCalculator.TagImpact> result = TagImpactCalculator.analyze(samples, minGroup);
        return new TagResponse(result, minGroup,
                message(result.isEmpty() ? "tags.insufficient" : "disclaimer", locale));
    }

    @Transactional
    public AnomalyResponse anomalies(UUID userId, LocalDate from, LocalDate to, Locale locale) {
        Range r = open(userId, from, to);
        List<DailyAggregate> days = scored(userId, r);
        double threshold = settings.get(SystemSettingKey.ANOMALY_THRESHOLD_X10) / 10.0;
        List<UnusualDay> result = AnomalyDetector
                .detect(days.stream().mapToDouble(DailyAggregate::getSelfScore).toArray(), threshold)
                .stream()
                .map(a -> new UnusualDay(days.get(a.index()).getId().getDay(), a.value(), a.zScore()))
                .toList();
        String note = days.size() < AnomalyDetector.MIN_POINTS ? "anomalies.insufficient" : "disclaimer";
        return new AnomalyResponse(result, threshold, message(note, locale));
    }

    private Range open(UUID userId, LocalDate from, LocalDate to) {
        consents.require(userId, ConsentType.DIARY);
        LocalDate end = to != null ? to : LocalDate.now(userSettings.zone(userId));
        LocalDate start = from != null ? from : end.minusDays(90);
        if (start.isAfter(end) || start.plusDays(366).isBefore(end)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid period (max 366 days)");
        }
        accessLog.log(userId, "ANALYTICS_VIEWED");
        return new Range(start, end);
    }

    private List<DailyAggregate> scored(UUID userId, Range r) {
        return daily.findByIdUserIdAndIdDayBetweenOrderByIdDay(userId, r.from(), r.to()).stream()
                .filter(a -> a.getSelfScore() != null)
                .toList();
    }

    private List<DiaryEntry> entries(UUID userId, Range r) {
        return diary.findByUserIdAndEntryDateBetweenOrderByEntryDateDesc(userId, r.from(), r.to());
    }

    private String message(String key, Locale locale) {
        return messages.getMessage(key, null, locale);
    }
}
