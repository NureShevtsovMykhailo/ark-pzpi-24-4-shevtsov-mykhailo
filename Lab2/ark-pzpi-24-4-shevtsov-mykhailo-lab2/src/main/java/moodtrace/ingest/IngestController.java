package moodtrace.ingest;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import moodtrace.ingest.IngestDtos.PacketRequest;
import moodtrace.ingest.IngestDtos.PacketResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/sessions")
@RequiredArgsConstructor
public class IngestController {

    private final PacketIngestService ingestService;

    @PostMapping("/{sessionId}/packets")
    public ResponseEntity<PacketResponse> receive(@AuthenticationPrincipal UUID userId,
                                                  @PathVariable UUID sessionId,
                                                  @Valid @RequestBody PacketRequest req) {
        PacketResponse response = ingestService.ingest(userId, sessionId, req);
        HttpStatus status = "ACCEPTED".equals(response.status()) ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(response);
    }
}