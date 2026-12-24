package moodtrace.research;

import lombok.RequiredArgsConstructor;
import moodtrace.aggregation.DailyAggregateRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Панель дослідника: лише анонімні агрегати тих, хто дав згоду RESEARCH (доступ: роль RESEARCHER). */
@RestController
@RequestMapping("/api/research")
@RequiredArgsConstructor
public class ResearchController {

    public record ResearchResponse(String status, long participants, Long validDays,
                                   Double meanSelfScore, Double meanMotion, String note) {}

    private final DailyAggregateRepository daily;

    @Value("${app.research.min-participants:3}")
    private int minParticipants;

    @GetMapping("/aggregates")
    @Transactional(readOnly = true)
    public ResearchResponse aggregates() {
        ResearchAggregate a = daily.researchAggregate();
        long participants = a.participants() == null ? 0 : a.participants();
        if (participants < minParticipants) {
            return new ResearchResponse("INSUFFICIENT_PARTICIPANTS", participants, null, null, null,
                    "Потрібно щонайменше " + minParticipants + " учасників, щоб не розкривати окремих людей.");
        }
        return new ResearchResponse("OK", participants, a.validDays(), a.meanSelfScore(), a.meanMotion(),
                "Агрегати за придатними днями учасників, які дали згоду; індивідуальних даних немає.");
    }
}
