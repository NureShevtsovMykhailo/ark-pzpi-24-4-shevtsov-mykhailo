package moodtrace.summary;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import moodtrace.summary.SummaryDtos.SummaryRequest;
import moodtrace.summary.SummaryDtos.SummaryResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/summaries")
@RequiredArgsConstructor
public class SummaryController {

    private final SummaryService summaryService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SummaryResponse create(@AuthenticationPrincipal UUID userId,
                                  @Valid @RequestBody SummaryRequest req) {
        return summaryService.create(userId, req);
    }

    @GetMapping
    public List<SummaryResponse> list(@AuthenticationPrincipal UUID userId) {
        return summaryService.list(userId);
    }
}
