package moodtrace.analytics;

import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/analytics")
@RequiredArgsConstructor
public class AnalyticsController {
    private final AnalyticsService service;

    @GetMapping("/trend")
    public AnalyticsService.TrendResponse trend(@AuthenticationPrincipal UUID userId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestHeader(value = "Accept-Language", required = false) String language) {
        return service.trend(userId, from, to, locale(language));
    }

    @GetMapping("/weekly")
    public AnalyticsService.WeeklyResponse weekly(@AuthenticationPrincipal UUID userId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestHeader(value = "Accept-Language", required = false) String language) {
        return service.weekly(userId, from, to, locale(language));
    }

    @GetMapping("/tags")
    public AnalyticsService.TagResponse tags(@AuthenticationPrincipal UUID userId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestHeader(value = "Accept-Language", required = false) String language) {
        return service.tags(userId, from, to, locale(language));
    }

    @GetMapping("/anomalies")
    public AnalyticsService.AnomalyResponse anomalies(@AuthenticationPrincipal UUID userId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestHeader(value = "Accept-Language", required = false) String language) {
        return service.anomalies(userId, from, to, locale(language));
    }

    /** Типово українська; en-US також змінює перший день тижня. */
    static Locale locale(String header) {
        if (header == null || header.isBlank()) {
            return Locale.forLanguageTag("uk-UA");
        }
        return Locale.forLanguageTag(header.split("[,;]")[0].trim());
    }
}
