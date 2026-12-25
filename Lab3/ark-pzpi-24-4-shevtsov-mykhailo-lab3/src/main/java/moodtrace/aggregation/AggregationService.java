package moodtrace.aggregation;

import moodtrace.admin.SystemSettingKey;
import moodtrace.admin.SystemSettingsService;
import lombok.RequiredArgsConstructor;
import moodtrace.aggregation.WindowMath.PacketSlice;
import moodtrace.diary.DiaryEntryRepository;
import moodtrace.episode.EpisodeService;
import moodtrace.ingest.PacketCodec;
import moodtrace.ingest.SensorPacket;
import moodtrace.ingest.SensorPacketRepository;
import moodtrace.settings.SettingsService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Хвилинні вікна, добові агрегати та пошук епізодів.
 * Усі обчислення ідемпотентні: вікно перераховується з усіх пакетів, що його перекривають.
 */
@Service
@RequiredArgsConstructor
public class AggregationService {

    private static final int BATCH = 20_000;

    private final SensorPacketRepository packets;
    private final MinuteWindowRepository windows;
    private final DailyAggregateRepository daily;
    private final DiaryEntryRepository diary;
    private final SettingsService settings;
    private final EpisodeService episodes;
    private final SystemSettingsService systemSettings;

    /** Один цикл планового завдання (щохвилини). Повертає кількість оброблених пакетів. */
    @Transactional
    public int runCycle() {
        List<SensorPacket> pending = packets.findUnprocessed(PageRequest.of(0, BATCH));
        if (pending.isEmpty()) {
            return 0;
        }
        Map<UUID, Set<Long>> minutesByUser = new HashMap<>();
        for (SensorPacket p : pending) {
            UUID userId = p.getSession().getUser().getId();
            long start = p.getId().getStartTs().toEpochMilli();
            Set<Long> minutes = minutesByUser.computeIfAbsent(userId, k -> new TreeSet<>());
            minutes.add(WindowMath.floorMinute(start));
            minutes.add(WindowMath.floorMinute(start + WindowMath.PACKET_MS - 1));
            p.setProcessed(true);
        }
        for (Map.Entry<UUID, Set<Long>> e : minutesByUser.entrySet()) {
            UUID userId = e.getKey();
            ZoneId zone = settings.zone(userId);
            Set<LocalDate> days = new TreeSet<>();
            for (long minute : e.getValue()) {
                recomputeWindow(userId, minute);
                days.add(Instant.ofEpochMilli(minute).atZone(zone).toLocalDate());
            }
            for (LocalDate day : days) {
                refreshDay(userId, day);
                episodes.detectForDay(userId, day);
            }
        }
        return pending.size();
    }

    private void recomputeWindow(UUID userId, long minuteMs) {
        List<SensorPacket> list = packets.findForUser(userId,
                Instant.ofEpochMilli(minuteMs - WindowMath.PACKET_MS),
                Instant.ofEpochMilli(minuteMs + WindowMath.MINUTE_MS));
        List<PacketSlice> slices = list.stream()
                .map(p -> new PacketSlice(p.getId().getStartTs().toEpochMilli(),
                        PacketCodec.decodeAccel(p.getAccel()), p.getContact(), PacketCodec.decodeHr(p.getHr())))
                .toList();
        WindowMath.Result r = WindowMath.computeMinute(minuteMs, slices);
        if (r == null) {
            return;
        }
        MinuteWindowId id = new MinuteWindowId(userId, Instant.ofEpochMilli(minuteMs));
        MinuteWindow w = windows.findById(id).orElseGet(() -> {
            MinuteWindow created = new MinuteWindow();
            created.setId(id);
            return created;
        });
        w.setMotion(r.motion());
        w.setAvgHr(r.avgHr());
        w.setContactQuality(r.contactQuality());
        w.setQuality(r.quality());
        windows.save(w);
    }

    /** Перераховує добовий агрегат: денний рух, кількість якісних вікон, придатність, середня самооцінка. */
    @Transactional
    public void refreshDay(UUID userId, LocalDate day) {
        ZoneId zone = settings.zone(userId);
        Instant from = day.atStartOfDay(zone).toInstant();
        Instant to = day.plusDays(1).atStartOfDay(zone).toInstant();
        List<MinuteWindow> list = windows.findInRange(userId, from, to);

        int quality = 0;
        double sum = 0;
        int count = 0;
        for (MinuteWindow w : list) {
            if (w.isQuality()) {
                quality++;
                if (w.getMotion() != null) {
                    sum += w.getMotion();
                    count++;
                }
            }
        }
        Double motion = count == 0 ? null : sum / count;
        Double selfScore = diary.averageScore(userId, day);

        DailyAggregateId id = new DailyAggregateId(userId, day);
        Optional<DailyAggregate> existing = daily.findById(id);
        if (list.isEmpty() && selfScore == null) {
            existing.ifPresent(daily::delete);
            return;
        }
        DailyAggregate a = existing.orElseGet(() -> {
            DailyAggregate created = new DailyAggregate();
            created.setId(id);
            return created;
        });
        a.setMotion(motion);
        a.setQualityWindows(quality);
        a.setValidDay(quality >= systemSettings.get(SystemSettingKey.MIN_QUALITY_WINDOWS));
        a.setSelfScore(selfScore);
        daily.save(a);
    }

    /** Щогодинне завдання: перераховує сьогодні та вчора для користувачів з вікнами за останні 48 год. */
    @Transactional
    public void rebuildRecentDays() {
        Instant since = Instant.now().minus(48, ChronoUnit.HOURS);
        for (UUID userId : windows.findActiveUserIds(since)) {
            LocalDate today = LocalDate.now(settings.zone(userId));
            refreshDay(userId, today);
            refreshDay(userId, today.minusDays(1));
        }
    }
}
