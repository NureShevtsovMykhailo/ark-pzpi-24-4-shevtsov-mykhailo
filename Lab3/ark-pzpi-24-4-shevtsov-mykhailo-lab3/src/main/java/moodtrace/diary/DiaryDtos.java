package moodtrace.diary;

import jakarta.validation.constraints.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class DiaryDtos {

    private DiaryDtos() {}

    public record EntryRequest(
            @NotNull @Min(1) @Max(10) Short score,
            @Size(max = 5000) String note,
            LocalDate entryDate,
            List<@NotBlank @Size(max = 50) String> tags) {}

    public record EntryResponse(
            UUID id,
            short score,
            String note,
            LocalDate entryDate,
            List<String> tags,
            Instant createdAt,
            Instant updatedAt) {

        public static EntryResponse of(DiaryEntry e) {
            List<String> tagNames = e.getTags().stream().map(Tag::getName).sorted().toList();
            return new EntryResponse(e.getId(), e.getScore(), e.getNote(), e.getEntryDate(),
                    tagNames, e.getCreatedAt(), e.getUpdatedAt());
        }
    }
}