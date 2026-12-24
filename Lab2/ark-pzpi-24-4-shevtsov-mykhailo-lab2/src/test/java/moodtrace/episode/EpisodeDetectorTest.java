package moodtrace.episode;

import moodtrace.episode.EpisodeDetector.Episode;
import moodtrace.episode.EpisodeDetector.Point;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EpisodeDetectorTest {

    private static final Instant T0 = Instant.parse("2026-01-01T10:00:00Z");
    private static final double BASELINE = 70.0;

    private static List<Point> run(int fromMinute, int minutes, double hr, double motion, boolean quality) {
        List<Point> list = new ArrayList<>();
        for (int i = 0; i < minutes; i++) {
            list.add(new Point(T0.plus(fromMinute + i, ChronoUnit.MINUTES), motion, hr, quality));
        }
        return list;
    }

    @Test
    void sixMinutesAboveBaselinePlus20MakeOneEpisode() {
        List<Episode> eps = EpisodeDetector.detect(run(0, 6, 95, 0.01, true), BASELINE);
        assertEquals(1, eps.size());
        assertEquals(6, eps.get(0).minutes());
        assertEquals(95.0, eps.get(0).avgHr(), 1e-9);
        assertEquals(T0, eps.get(0).start());
    }

    @Test
    void fourMinutesAreTooShort() {
        assertTrue(EpisodeDetector.detect(run(0, 4, 100, 0.01, true), BASELINE).isEmpty());
    }

    @Test
    void pulseBelowThresholdIsIgnored() {
        assertTrue(EpisodeDetector.detect(run(0, 10, 89, 0.01, true), BASELINE).isEmpty()); // < 70 + 20
        assertEquals(1, EpisodeDetector.detect(run(0, 10, 90, 0.01, true), BASELINE).size());
    }

    @Test
    void movementBreaksEpisode() {
        assertTrue(EpisodeDetector.detect(run(0, 10, 100, 0.20, true), BASELINE).isEmpty());
    }

    @Test
    void lowQualityWindowsAreIgnored() {
        assertTrue(EpisodeDetector.detect(run(0, 10, 100, 0.01, false), BASELINE).isEmpty());
    }

    @Test
    void gapOfThreeMinutesMergesEpisodes() {
        List<Point> pts = new ArrayList<>(run(0, 5, 95, 0.01, true));
        pts.addAll(run(8, 5, 95, 0.01, true)); // проміжок: хвилини 5, 6, 7
        List<Episode> eps = EpisodeDetector.detect(pts, BASELINE);
        assertEquals(1, eps.size());
        assertEquals(13, eps.get(0).minutes());
    }

    @Test
    void gapOfFourMinutesKeepsEpisodesSeparate() {
        List<Point> pts = new ArrayList<>(run(0, 5, 95, 0.01, true));
        pts.addAll(run(9, 5, 95, 0.01, true));
        assertEquals(2, EpisodeDetector.detect(pts, BASELINE).size());
    }

    @Test
    void atMostFiveLongestEpisodesPerDay() {
        List<Point> pts = new ArrayList<>();
        for (int k = 0; k < 7; k++) {
            pts.addAll(run(k * 20, 5 + k, 95, 0.01, true)); // довжини 5..11, проміжки великі
        }
        List<Episode> all = EpisodeDetector.detect(pts, BASELINE);
        assertEquals(7, all.size());
        List<Episode> top = EpisodeDetector.topPerDay(all);
        assertEquals(5, top.size());
        assertTrue(top.stream().allMatch(e -> e.minutes() >= 7)); // 5 і 6 хв відкинуто
        assertTrue(top.get(0).start().isBefore(top.get(4).start())); // хронологічний порядок
    }
}
