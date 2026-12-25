package moodtrace.diary;

import lombok.RequiredArgsConstructor;
import moodtrace.aggregation.AggregationService;
import moodtrace.auth.UserRepository;
import moodtrace.common.ApiException;
import moodtrace.consent.ConsentService;
import moodtrace.consent.ConsentType;
import moodtrace.diary.DiaryDtos.EntryRequest;
import moodtrace.diary.DiaryDtos.EntryResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class DiaryService {

    private final DiaryEntryRepository entries;
    private final TagRepository tags;
    private final UserRepository users;
    private final ConsentService consents;
    private final AggregationService aggregation;

    @Transactional
    public EntryResponse create(UUID userId, EntryRequest req) {
        consents.require(userId, ConsentType.DIARY);

        DiaryEntry entry = new DiaryEntry();
        entry.setUser(users.getReferenceById(userId));
        entry.setScore(req.score());
        entry.setNote(req.note());
        entry.setEntryDate(req.entryDate() != null ? req.entryDate() : LocalDate.now());
        entry.setTags(resolveTags(userId, req.tags()));
        DiaryEntry saved = entries.save(entry);
        aggregation.refreshDay(userId, saved.getEntryDate());
        return EntryResponse.of(saved);
    }

    @Transactional(readOnly = true)
    public List<EntryResponse> list(UUID userId, LocalDate from, LocalDate to) {
        consents.require(userId, ConsentType.DIARY);

        LocalDate end = to != null ? to : LocalDate.now();
        LocalDate start = from != null ? from : end.minusDays(30);
        return entries.findByUserIdAndEntryDateBetweenOrderByEntryDateDesc(userId, start, end)
                .stream().map(EntryResponse::of).toList();
    }

    @Transactional
    public EntryResponse update(UUID userId, UUID id, EntryRequest req) {
        consents.require(userId, ConsentType.DIARY);

        DiaryEntry entry = find(userId, id);
        LocalDate oldDate = entry.getEntryDate();
        entry.setScore(req.score());
        entry.setNote(req.note());
        if (req.entryDate() != null) {
            entry.setEntryDate(req.entryDate());
        }
        entry.getTags().clear();
        entry.getTags().addAll(resolveTags(userId, req.tags()));
        DiaryEntry saved = entries.save(entry);
        aggregation.refreshDay(userId, saved.getEntryDate());
        if (!oldDate.equals(saved.getEntryDate())) {
            aggregation.refreshDay(userId, oldDate);
        }
        return EntryResponse.of(saved);
    }

    @Transactional
    public void delete(UUID userId, UUID id) {
        consents.require(userId, ConsentType.DIARY);
        DiaryEntry entry = find(userId, id);
        LocalDate day = entry.getEntryDate();
        entries.delete(entry);
        aggregation.refreshDay(userId, day);
    }

    private DiaryEntry find(UUID userId, UUID id) {
        return entries.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Entry not found"));
    }

    private Set<Tag> resolveTags(UUID userId, List<String> names) {
        Set<Tag> result = new HashSet<>();
        if (names == null) {
            return result;
        }
        for (String raw : names) {
            String name = raw.trim();
            Tag tag = tags.findByUserIdAndName(userId, name).orElseGet(() -> {
                Tag t = new Tag();
                t.setUser(users.getReferenceById(userId));
                t.setName(name);
                return tags.save(t);
            });
            result.add(tag);
        }
        return result;
    }
}