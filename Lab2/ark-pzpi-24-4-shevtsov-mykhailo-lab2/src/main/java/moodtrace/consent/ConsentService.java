package moodtrace.consent;

import lombok.RequiredArgsConstructor;
import moodtrace.auth.UserRepository;
import moodtrace.common.ApiException;
import moodtrace.consent.ConsentDtos.ConsentResponse;
import moodtrace.privacy.DataEraser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ConsentService {

    private final ConsentRepository consents;
    private final ConsentHistoryRepository history;
    private final UserRepository users;
    private final DataEraser eraser;

    @Transactional(readOnly = true)
    public List<ConsentResponse> list(UUID userId) {
        return consents.findByUserId(userId).stream()
                .sorted(Comparator.comparing(Consent::getType))
                .map(ConsentResponse::of)
                .toList();
    }

    @Transactional(readOnly = true)
    public boolean isGranted(UUID userId, ConsentType type) {
        return consents.findByUserIdAndType(userId, type)
                .map(Consent::isGranted)
                .orElse(false);
    }

    /** Перевірка згоди перед чутливою дією: без згоди відповідь 403. */
    @Transactional(readOnly = true)
    public void require(UUID userId, ConsentType type) {
        if (!isGranted(userId, type)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Consent " + type + " is not granted");
        }
    }

    @Transactional
    public ConsentResponse update(UUID userId, ConsentType type, boolean granted) {
        Consent consent = consents.findByUserIdAndType(userId, type).orElseGet(() -> {
            Consent c = new Consent();
            c.setUser(users.getReferenceById(userId));
            c.setType(type);
            return c;
        });

        boolean changed = consent.getId() == null || consent.isGranted() != granted;
        consent.setGranted(granted);
        consent.setChangedAt(Instant.now());
        consents.save(consent);

        if (changed) {
            ConsentHistory entry = new ConsentHistory();
            entry.setUserId(userId);
            entry.setType(type);
            entry.setGranted(granted);
            history.save(entry);
        }
        if (!granted) {
            deleteData(userId, type);
        }
        return ConsentResponse.of(consent);
    }

    /** Відкликання згоди одразу видаляє відповідні дані (MF-2). */
    private void deleteData(UUID userId, ConsentType type) {
        switch (type) {
            case DIARY -> eraser.eraseDiary(userId);
            case MOTION -> eraser.eraseMotion(userId);
            case PULSE -> eraser.erasePulse(userId);
            case LLM -> eraser.eraseSummaries(userId);
            case RESEARCH -> { /* дані не копіюються: дослідник бачить лише агрегати згодних */ }
        }
    }
}
