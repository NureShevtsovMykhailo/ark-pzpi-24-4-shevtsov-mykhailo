package moodtrace.settings;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface FcmTokenRepository extends JpaRepository<FcmToken, UUID> {
    boolean existsByUserIdAndToken(UUID userId, String token);
}
