package moodtrace.admin;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AdminAuditService {
    private final AdminAuditRepository repo;

    @Transactional
    public void log(UUID adminId, String action, String target) {
        AdminAudit a = new AdminAudit();
        a.setAdminId(adminId);
        a.setAction(action);
        a.setTarget(target);
        repo.save(a);
    }
}
