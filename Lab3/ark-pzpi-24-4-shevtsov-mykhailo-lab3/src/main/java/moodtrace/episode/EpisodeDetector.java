package moodtrace.episode;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Пошук епізодів підвищеного пульсу у спокої (таблиця 2). Чиста логіка без Spring. */
public final class EpisodeDetector {

    public static final double REST_MOTION_G = 0.05;
    public static final double HR_DELTA = 20.0;
    public static final int MIN_MINUTES = 5;
    public static final int MAX_GAP_MINUTES = 3;
    public static final int MAX_PER_DAY = 5;
    private static final long MINUTE_MS = 60_000L;

    private EpisodeDetector() {}

    public record Point(Instant start, Double motion, Double avgHr, boolean quality) {}

    public record Episode(Instant start, Instant end, double avgHr) {
        public long minutes() {
            return (end.toEpochMilli() - start.toEpochMilli()) / MINUTE_MS;
        }
    }

    /** Якісне вікно у спокої з відомим пульсом. */
    public static boolean isResting(Point p) {
        return p.quality() && p.motion() != null && p.motion() < REST_MOTION_G && p.avgHr() != null;
    }

    public static List<Episode> detect(List<Point> points, double baseline) {
        List<Point> hot = points.stream()
                .filter(EpisodeDetector::isResting)
                .filter(p -> p.avgHr() >= baseline + HR_DELTA)
                .sorted(Comparator.comparing(Point::start))
                .toList();

        // 1) послідовні хвилини
        List<List<Point>> runs = new ArrayList<>();
        List<Point> current = new ArrayList<>();
        for (Point p : hot) {
            if (!current.isEmpty()) {
                Point last = current.get(current.size() - 1);
                if (p.start().toEpochMilli() - last.start().toEpochMilli() != MINUTE_MS) {
                    runs.add(current);
                    current = new ArrayList<>();
                }
            }
            current.add(p);
        }
        if (!current.isEmpty()) {
            runs.add(current);
        }

        // 2) відкидаємо короткі, зливаємо ті, між якими проміжок не більший за 3 хвилини
        List<List<Point>> merged = new ArrayList<>();
        for (List<Point> run : runs) {
            if (run.size() < MIN_MINUTES) {
                continue;
            }
            if (!merged.isEmpty()) {
                List<Point> prev = merged.get(merged.size() - 1);
                long gapMin = (run.get(0).start().toEpochMilli()
                        - prev.get(prev.size() - 1).start().toEpochMilli()) / MINUTE_MS - 1;
                if (gapMin <= MAX_GAP_MINUTES) {
                    prev.addAll(run);
                    continue;
                }
            }
            merged.add(new ArrayList<>(run));
        }

        List<Episode> result = new ArrayList<>();
        for (List<Point> run : merged) {
            double sum = 0;
            for (Point p : run) {
                sum += p.avgHr();
            }
            Instant start = run.get(0).start();
            Instant end = run.get(run.size() - 1).start().plusMillis(MINUTE_MS);
            result.add(new Episode(start, end, sum / run.size()));
        }
        return result;
    }

    /** Не більше 5 найдовших епізодів на добу, у хронологічному порядку. */
    public static List<Episode> topPerDay(List<Episode> episodes) {
        return episodes.stream()
                .sorted(Comparator.comparingLong(Episode::minutes).reversed())
                .limit(MAX_PER_DAY)
                .sorted(Comparator.comparing(Episode::start))
                .toList();
    }
}
