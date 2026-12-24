package moodtrace.summary;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import moodtrace.aggregation.DailyAggregateRepository;
import moodtrace.common.ApiException;
import moodtrace.consent.ConsentService;
import moodtrace.consent.ConsentType;
import moodtrace.diary.DiaryEntry;
import moodtrace.diary.DiaryEntryRepository;
import moodtrace.diary.Tag;
import moodtrace.episode.EpisodeDtos.EpisodeResponse;
import moodtrace.episode.EpisodeService;
import moodtrace.privacy.AccessLogService;
import moodtrace.settings.SettingsService;
import moodtrace.summary.SummaryDtos.SummaryRequest;
import moodtrace.summary.SummaryDtos.SummaryResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Модуль 3: підсумок нотаток мовною моделлю (без сирих сигналів). */
@Service
@RequiredArgsConstructor
public class SummaryService {

    public static final int MAX_PERIOD_DAYS = 93;
    public static final int MAX_ENTRIES = 200;
    public static final int MAX_NOTE_CHARS = 500;
    public static final int MAX_PAYLOAD_CHARS = 30_000;
    public static final int MAX_PER_HOUR = 10;

    private final DiaryEntryRepository diary;
    private final DailyAggregateRepository daily;
    private final SummaryRepository summaries;
    private final EpisodeService episodeService;
    private final ConsentService consents;
    private final SettingsService settings;
    private final AccessLogService accessLog;
    private final SummaryGenerator generator;
    private final LlmClient llm;
    private final ObjectMapper mapper;

    @Transactional
    public SummaryResponse create(UUID userId, SummaryRequest req) {
        consents.require(userId, ConsentType.DIARY);
        consents.require(userId, ConsentType.LLM);

        if (req.to().isBefore(req.from())
                || ChronoUnit.DAYS.between(req.from(), req.to()) >= MAX_PERIOD_DAYS) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Period must be from 1 to " + MAX_PERIOD_DAYS + " days");
        }
        if (summaries.countByUserIdAndCreatedAtAfter(userId, Instant.now().minus(1, ChronoUnit.HOURS)) >= MAX_PER_HOUR) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Summary limit reached, try again later");
        }

        List<DiaryEntry> entries = new ArrayList<>(
                diary.findByUserIdAndEntryDateBetweenOrderByEntryDateDesc(userId, req.from(), req.to()));
        if (entries.isEmpty()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "No diary entries in the period");
        }
        java.util.Collections.reverse(entries); // від старих до нових
        if (entries.size() > MAX_ENTRIES) {
            entries = entries.subList(entries.size() - MAX_ENTRIES, entries.size());
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("period", Map.of("from", req.from().toString(), "to", req.to().toString()));

        List<Map<String, Object>> entryList = new ArrayList<>();
        List<String> entryIds = new ArrayList<>();
        for (DiaryEntry e : entries) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("date", e.getEntryDate().toString());
            m.put("score", e.getScore());
            m.put("tags", e.getTags().stream().map(Tag::getName).sorted().toList());
            String note = e.getNote();
            if (note != null && !note.isBlank()) {
                m.put("note", note.length() > MAX_NOTE_CHARS ? note.substring(0, MAX_NOTE_CHARS) : note);
            }
            entryList.add(m);
            entryIds.add(e.getId().toString());
        }
        payload.put("entries", entryList);

        // сенсорні дані — лише за відповідними згодами, і лише агрегати
        ZoneId zone = settings.zone(userId);
        if (consents.isGranted(userId, ConsentType.MOTION)) {
            List<Map<String, Object>> motion = new ArrayList<>();
            daily.findByIdUserIdAndIdDayBetweenOrderByIdDay(userId, req.from(), req.to()).forEach(a -> {
                if (a.getMotion() != null) {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("date", a.getId().getDay().toString());
                    m.put("motion", a.getMotion());
                    m.put("validDay", a.isValidDay());
                    motion.add(m);
                }
            });
            payload.put("dailyMotion", motion);
        }
        if (consents.isGranted(userId, ConsentType.PULSE)) {
            List<Map<String, Object>> eps = new ArrayList<>();
            for (EpisodeResponse ep : episodeService.inRange(userId,
                    req.from().atStartOfDay(zone).toInstant(), req.to().plusDays(1).atStartOfDay(zone).toInstant())) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("time", ep.startedAt().toString());
                m.put("avgHr", Math.round(ep.avgHr()));
                if (ep.answer() != null) {
                    m.put("category", ep.answer().category().name());
                    if (ep.answer().freeText() != null) {
                        m.put("freeText", ep.answer().freeText());
                    }
                }
                eps.add(m);
            }
            payload.put("episodes", eps);
        }

        String json;
        try {
            json = mapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Cannot build LLM request");
        }
        if (json.length() > MAX_PAYLOAD_CHARS) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "Too much data for one summary, shorten the period");
        }

        SummaryGenerator.Generated g = generator.generate(json);

        Map<String, Object> content = new LinkedHashMap<>();
        content.put("selfReport", g.selfReport());
        content.put("sensorData", g.sensorData());
        content.put("entryIds", entryIds);
        content.put("model", llm.modelName());

        Summary s = new Summary();
        s.setUserId(userId);
        s.setPeriodFrom(req.from());
        s.setPeriodTo(req.to());
        s.setContent(content);
        summaries.save(s);
        accessLog.log(userId, "SUMMARY_CREATED");
        return SummaryResponse.of(s);
    }

    @Transactional(readOnly = true)
    public List<SummaryResponse> list(UUID userId) {
        return summaries.findByUserIdOrderByCreatedAtDesc(userId).stream().map(SummaryResponse::of).toList();
    }
}
