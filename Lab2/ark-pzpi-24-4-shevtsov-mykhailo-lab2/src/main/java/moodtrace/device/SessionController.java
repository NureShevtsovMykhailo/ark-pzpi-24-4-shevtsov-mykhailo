package moodtrace.device;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import moodtrace.device.SessionDtos.SessionResponse;
import moodtrace.device.SessionDtos.StartSessionRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/sessions")
@RequiredArgsConstructor
public class SessionController {

    private final SessionService sessionService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SessionResponse start(@AuthenticationPrincipal UUID userId,
                                 @Valid @RequestBody(required = false) StartSessionRequest req) {
        return sessionService.start(userId, req != null ? req.deviceName() : null);
    }

    @PostMapping("/{id}/stop")
    public SessionResponse stop(@AuthenticationPrincipal UUID userId, @PathVariable UUID id) {
        return sessionService.stop(userId, id);
    }
}