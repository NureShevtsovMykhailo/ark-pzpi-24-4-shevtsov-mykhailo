package moodtrace.consent;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import moodtrace.consent.ConsentDtos.ConsentResponse;
import moodtrace.consent.ConsentDtos.ConsentUpdateRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/consents")
@RequiredArgsConstructor
public class ConsentController {

    private final ConsentService consentService;

    @GetMapping
    public List<ConsentResponse> list(@AuthenticationPrincipal UUID userId) {
        return consentService.list(userId);
    }

    @PutMapping
    public ConsentResponse update(@AuthenticationPrincipal UUID userId,
                                  @Valid @RequestBody ConsentUpdateRequest req) {
        return consentService.update(userId, req.type(), req.granted());
    }
}