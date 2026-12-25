package moodtrace.episode;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import moodtrace.episode.EpisodeDtos.AnswerRequest;
import moodtrace.episode.EpisodeDtos.EpisodeResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/episodes")
@RequiredArgsConstructor
public class EpisodeController {

    private final EpisodeService episodeService;

    @GetMapping
    public List<EpisodeResponse> list(@AuthenticationPrincipal UUID userId,
                                      @RequestParam(required = false)
                                      @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return episodeService.list(userId, date);
    }

    @PutMapping("/{id}/answer")
    public EpisodeResponse answer(@AuthenticationPrincipal UUID userId,
                                  @PathVariable UUID id,
                                  @Valid @RequestBody AnswerRequest req) {
        return episodeService.answer(userId, id, req);
    }
}
