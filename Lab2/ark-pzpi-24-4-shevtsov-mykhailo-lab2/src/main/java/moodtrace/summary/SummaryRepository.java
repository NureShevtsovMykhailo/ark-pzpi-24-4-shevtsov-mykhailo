package moodtrace.summary;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface SummaryRepository extends JpaRepository<Summary, UUID> {

    List<Summary> findByUserIdOrderByCreatedAtDesc(UUID userId);

    long countByUserIdAndCreatedAtAfter(UUID userId, Instant after);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from Summary s where s.userId = :userId")
    void deleteByUserId(@Param("userId") UUID userId);
}
