package moodtrace.episode;

import lombok.RequiredArgsConstructor;
import moodtrace.aggregation.MinuteWindow;
import moodtrace.aggregation.MinuteWindowRepository;
import moodtrace.common.ApiException;
import moodtrace.consent.ConsentService;
import moodtrace.consent.ConsentType;
import moodtrace.episode.EpisodeDetector.Episode;
import moodtrace.episode.EpisodeDetector.Point;
import moodtrace.episode.EpisodeDtos.AnswerRequest;
import moodtrace.episode.EpisodeDtos.EpisodeResponse;
import moodtrace.privacy.AccessLogService;
import moodtrace.settings.SettingsService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class EpisodeService {

    private final PulseEpisodeRepository episodes;
    private final EpisodeAnswerRepository answers;
    private final MinuteWindowRepository windows;
    private final ConsentService consents;
    private final SettingsService settings;
    private final AccessLogService accessLog;

    /** Пошук епізодів за добу (викликається після обчислення хвилинних вікон). Без згоди PULSE нічого не робить. */
    @Transactional
    public void detectForDay(UUID userId, LocalDate day) {
        if (!consents.isGranted(userId, ConsentType.PULSE)) {
            return;
        }
        ZoneId zone = settings.zone(userId);
        Instant dayStart = day.atStartOfDay(zone).toInstant();
        Instant dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant();

        List<Point> points = windows.findInRange(userId, dayEnd.minus(7, ChronoUnit.DAYS), dayEnd).stream()
                .map(w -> new Point(w.getId().getWindowStart(), w.getMotion(), w.getAvgHr(), w.isQuality()))
                .toList();

        OptionalDouble baseline = BaselineCalculator.baseline(points, zone);
        if (baseline.isEmpty()) {
            return; // менше 3 днів даних у спокої
        }

        List<Point> dayPoints = points.stream()
                .filter(p -> !p.start().isBefore(dayStart) && p.start().isBefore(dayEnd))
                .toList();
        List<Episode> found = EpisodeDetector.topPerDay(EpisodeDetector.detect(dayPoints, baseline.getAsDouble()));

        List<PulseEpisode> existing = new ArrayList<>(episodes.findOverlapping(userId, dayStart, dayEnd));
        for (Episode e : found) {
            PulseEpisode overlap = existing.stream()
                    .filter(x -> x.getStartedAt().isBefore(e.end()) && x.getEndedAt().isAfter(e.start()))
                    .findFirst().orElse(null);
            if (overlap != null) {
                // епізод ще триває/уточнився: оновлюємо, якщо користувач ще не відповів
                if (!answers.existsById(overlap.getId())) {
                    overlap.setStartedAt(e.start());
                    overlap.setEndedAt(e.end());
                    overlap.setAvgHr(e.avgHr());
                    overlap.setBaselineHr(baseline.getAsDouble());
                    episodes.save(overlap);
                }
                continue;
            }
            if (existing.size() >= EpisodeDetector.MAX_PER_DAY) {
                continue;
            }
            PulseEpisode created = new PulseEpisode();
            created.setUserId(userId);
            created.setStartedAt(e.start());
            created.setEndedAt(e.end());
            created.setAvgHr(e.avgHr());
            created.setBaselineHr(baseline.getAsDouble());
            existing.add(episodes.save(created));
        }
    }

    @Transactional
    public List<EpisodeResponse> list(UUID userId, LocalDate date) {
        consents.require(userId, ConsentType.PULSE);
        ZoneId zone = settings.zone(userId);
        LocalDate day = date != null ? date : LocalDate.now(zone);
        List<EpisodeResponse> result = inRange(userId,
                day.atStartOfDay(zone).toInstant(), day.plusDays(1).atStartOfDay(zone).toInstant());
        accessLog.log(userId, "EPISODES_VIEWED");
        return result;
    }

    @Transactional(readOnly = true)
    public List<EpisodeResponse> inRange(UUID userId, Instant from, Instant to) {
        return withAnswers(episodes.findOverlapping(userId, from, to));
    }

    @Transactional(readOnly = true)
    public List<EpisodeResponse> listAll(UUID userId) {
        return withAnswers(episodes.findByUserIdOrderByStartedAt(userId));
    }

    @Transactional
    public EpisodeResponse answer(UUID userId, UUID episodeId, AnswerRequest req) {
        consents.require(userId, ConsentType.PULSE);
        PulseEpisode episode = episodes.findByIdAndUserId(episodeId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Episode not found"));

        EpisodeAnswer answer = answers.findById(episodeId).orElseGet(() -> {
            EpisodeAnswer a = new EpisodeAnswer();
            a.setEpisodeId(episodeId);
            return a;
        });
        answer.setCategory(req.category());
        String text = req.freeText() == null ? null : req.freeText().trim();
        answer.setFreeText(text == null || text.isEmpty() ? null : text);
        answer.setAnsweredAt(Instant.now());
        answers.save(answer);
        return EpisodeResponse.of(episode, answer);
    }

    private List<EpisodeResponse> withAnswers(List<PulseEpisode> list) {
        List<UUID> ids = list.stream().map(PulseEpisode::getId).toList();
        Map<UUID, EpisodeAnswer> byId = answers.findAllById(ids).stream()
                .collect(Collectors.toMap(EpisodeAnswer::getEpisodeId, Function.identity()));
        return list.stream().map(e -> EpisodeResponse.of(e, byId.get(e.getId()))).toList();
    }
}
