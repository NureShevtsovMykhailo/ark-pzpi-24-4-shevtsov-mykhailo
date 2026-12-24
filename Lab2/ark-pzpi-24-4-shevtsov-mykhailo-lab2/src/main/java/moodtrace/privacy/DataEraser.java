package moodtrace.privacy;

import lombok.RequiredArgsConstructor;
import moodtrace.aggregation.DailyAggregateRepository;
import moodtrace.aggregation.MinuteWindowRepository;
import moodtrace.device.DeviceRepository;
import moodtrace.device.WearSessionRepository;
import moodtrace.diary.DiaryEntryRepository;
import moodtrace.diary.TagRepository;
import moodtrace.episode.PulseEpisodeRepository;
import moodtrace.ingest.SensorPacketRepository;
import moodtrace.summary.SummaryRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Видалення даних за типами згод (MF-2) та повне видалення (DELETE /api/me/data). */
@Component
@RequiredArgsConstructor
public class DataEraser {

    private final DiaryEntryRepository diaryEntries;
    private final TagRepository tags;
    private final SensorPacketRepository packets;
    private final MinuteWindowRepository windows;
    private final DailyAggregateRepository daily;
    private final PulseEpisodeRepository episodes;
    private final SummaryRepository summaries;
    private final WearSessionRepository sessions;
    private final DeviceRepository devices;

    /** Записи, теги, самооцінки в агрегатах та підсумки (вони містять нотатки). */
    @Transactional
    public void eraseDiary(UUID userId) {
        diaryEntries.deleteByUserId(userId);
        tags.deleteByUserId(userId);
        daily.clearSelfScore(userId);
        summaries.deleteByUserId(userId);
    }

    /** Сирі пакети, хвилинні вікна, рух у агрегатах та епізоди (вони обчислені з руху). */
    @Transactional
    public void eraseMotion(UUID userId) {
        packets.purgeByUserId(userId);
        windows.deleteByUserId(userId);
        daily.clearMotion(userId);
        episodes.deleteByUserId(userId);
    }

    /** Епізоди з відповідями та значення пульсу у пакетах і вікнах. */
    @Transactional
    public void erasePulse(UUID userId) {
        episodes.deleteByUserId(userId);
        windows.clearHr(userId);
        packets.zeroHrByUserId(userId);
    }

    @Transactional
    public void eraseSummaries(UUID userId) {
        summaries.deleteByUserId(userId);
    }

    /** Усе, крім облікового запису, налаштувань та журналів (журнал зберігає лише факт видалення). */
    @Transactional
    public void eraseAll(UUID userId) {
        eraseDiary(userId);
        eraseMotion(userId);
        erasePulse(userId);
        sessions.deleteByUserId(userId);
        devices.deleteByUserId(userId);
        daily.deleteByUserId(userId);
    }
}
