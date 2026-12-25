package moodtrace.device;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface WearSessionRepository extends JpaRepository<WearSession, UUID> {
    Optional<WearSession> findByIdAndUserId(UUID id, UUID userId);
    Optional<WearSession> findFirstByUserIdAndStatus(UUID userId, SessionStatus status);

    java.util.List<WearSession> findByUserIdOrderByStartedAtDesc(UUID userId);

    @org.springframework.data.jpa.repository.Modifying(clearAutomatically = true, flushAutomatically = true)
    @org.springframework.data.jpa.repository.Query("delete from WearSession s where s.user.id = :userId")
    void deleteByUserId(@org.springframework.data.repository.query.Param("userId") UUID userId);
}
