package moodtrace.stats;

import lombok.RequiredArgsConstructor;
import moodtrace.stats.StatsDtos.CorrelationResponse;
import moodtrace.stats.StatsDtos.DailyStat;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/stats")
@RequiredArgsConstructor
public class StatsController {

    private final StatsService statsService;

    @GetMapping("/daily")
    public List<DailyStat> daily(@AuthenticationPrincipal UUID userId,
                                 @RequestParam(required = false)
                                 @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                 @RequestParam(required = false)
                                 @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return statsService.daily(userId, from, to);
    }

    @GetMapping("/correlation")
    public CorrelationResponse correlation(@AuthenticationPrincipal UUID userId) {
        return statsService.correlation(userId);
    }
}
