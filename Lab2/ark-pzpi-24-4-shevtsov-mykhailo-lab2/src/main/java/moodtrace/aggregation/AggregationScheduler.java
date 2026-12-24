package moodtrace.aggregation;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import moodtrace.episode.EveningQuestionService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

/** Планові завдання Spring (@Scheduled). Збій одного циклу не зупиняє наступні. */
@Slf4j
@Component
@RequiredArgsConstructor
public class AggregationScheduler {

    private final AggregationService aggregation;
    private final EveningQuestionService evening;

    /** Щохвилини: нові пакети -> хвилинні вікна -> добові агрегати -> епізоди. */
    @Scheduled(cron = "0 * * * * *")
    public void everyMinute() {
        try {
            int n = aggregation.runCycle();
            if (n > 0) {
                log.info("Aggregation: processed {} packets", n);
            }
        } catch (Exception e) {
            log.error("Aggregation cycle failed", e);
        }
    }

    /** Щогодини на 10-й хвилині: перерахунок добових агрегатів за сьогодні й учора. */
    @Scheduled(cron = "0 10 * * * *")
    public void hourly() {
        try {
            aggregation.rebuildRecentDays();
        } catch (Exception e) {
            log.error("Hourly rebuild failed", e);
        }
    }

    /** Кожні 5 хвилин: вечірні запитання про епізоди пульсу. */
    @Scheduled(cron = "0 */5 * * * *")
    public void eveningQuestions() {
        try {
            int n = evening.run(Instant.now());
            if (n > 0) {
                log.info("Evening questions sent to {} users", n);
            }
        } catch (Exception e) {
            log.error("Evening questions failed", e);
        }
    }
}
