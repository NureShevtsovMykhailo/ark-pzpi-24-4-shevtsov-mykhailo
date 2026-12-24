package moodtrace.privacy;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface DeletionRequestRepository extends JpaRepository<DeletionRequest, UUID> {
}
