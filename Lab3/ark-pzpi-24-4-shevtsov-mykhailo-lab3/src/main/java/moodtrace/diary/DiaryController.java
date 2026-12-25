package moodtrace.diary;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import moodtrace.diary.DiaryDtos.EntryRequest;
import moodtrace.diary.DiaryDtos.EntryResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/diary/entries")
@RequiredArgsConstructor
public class DiaryController {

    private final DiaryService diaryService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EntryResponse create(@AuthenticationPrincipal UUID userId,
                                @Valid @RequestBody EntryRequest req) {
        return diaryService.create(userId, req);
    }

    @GetMapping
    public List<EntryResponse> list(
            @AuthenticationPrincipal UUID userId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return diaryService.list(userId, from, to);
    }

    @PutMapping("/{id}")
    public EntryResponse update(@AuthenticationPrincipal UUID userId,
                                @PathVariable UUID id,
                                @Valid @RequestBody EntryRequest req) {
        return diaryService.update(userId, id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal UUID userId, @PathVariable UUID id) {
        diaryService.delete(userId, id);
    }
}