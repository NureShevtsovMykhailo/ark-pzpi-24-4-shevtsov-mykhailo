package moodtrace.admin;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminAuditRepository extends JpaRepository<AdminAudit, Long> {
    List<AdminAudit> findTop200ByOrderByAtDesc();
    List<AdminAudit> findByActionAndAtAfter(String action, Instant after);
}
