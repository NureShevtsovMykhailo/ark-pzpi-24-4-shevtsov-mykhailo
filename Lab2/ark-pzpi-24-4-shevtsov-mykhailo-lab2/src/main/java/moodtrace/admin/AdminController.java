package moodtrace.admin;

import lombok.RequiredArgsConstructor;
import moodtrace.auth.UserRepository;
import moodtrace.device.WearSessionRepository;
import moodtrace.ingest.SensorPacketRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Технічне обслуговування (роль ADMIN): лише лічильники, без доступу до змісту нотаток. */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    public record AdminStats(long users, long sessions, long packets) {}

    private final UserRepository users;
    private final WearSessionRepository sessions;
    private final SensorPacketRepository packets;

    @GetMapping("/stats")
    public AdminStats stats() {
        return new AdminStats(users.count(), sessions.count(), packets.count());
    }
}
