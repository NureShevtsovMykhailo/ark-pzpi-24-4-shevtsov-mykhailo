package moodtrace.consent;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ConsentHistoryRepository extends JpaRepository<ConsentHistory, Long> {

    java.util.List<ConsentHistory> findByUserIdOrderByChangedAtDesc(java.util.UUID userId);
}
