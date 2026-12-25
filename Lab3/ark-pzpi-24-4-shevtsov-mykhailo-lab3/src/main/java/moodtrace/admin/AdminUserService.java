package moodtrace.admin;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import moodtrace.auth.Role;
import moodtrace.auth.User;
import moodtrace.auth.UserRepository;
import moodtrace.common.ApiException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Управління користувачами. Вміст щоденників адміністратору недоступний. */
@Service
@RequiredArgsConstructor
public class AdminUserService {
    public record UserView(UUID id, String email, Role role, boolean blocked, Instant createdAt) {
        static UserView of(User u) {
            return new UserView(u.getId(), u.getEmail(), u.getRole(), u.isBlocked(), u.getCreatedAt());
        }
    }

    public record UserPage(long total, int page, List<UserView> items) {}

    private final UserRepository users;
    private final AdminAuditService audit;

    @Transactional(readOnly = true)
    public UserPage list(String query, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "page >= 0, size 1..100");
        }
        Page<User> result = users.findByEmailContainingIgnoreCase(
                query, PageRequest.of(page, size, Sort.by("email")));
        return new UserPage(result.getTotalElements(), page,
                result.getContent().stream().map(UserView::of).toList());
    }

    @Transactional
    public UserView changeRole(UUID adminId, UUID userId, Role role) {
        User user = target(adminId, userId);
        if (role != Role.ADMIN) {
            keepLastAdmin(user);
        }
        user.setRole(role);
        audit.log(adminId, "ROLE_" + role, userId.toString());
        return UserView.of(user);
    }

    @Transactional
    public UserView setBlocked(UUID adminId, UUID userId, boolean blocked) {
        User user = target(adminId, userId);
        if (blocked) {
            keepLastAdmin(user);
        }
        user.setBlocked(blocked);
        audit.log(adminId, blocked ? "USER_BLOCKED" : "USER_UNBLOCKED", userId.toString());
        return UserView.of(user);
    }

    /** Видалення облікового запису; пов'язані дані прибирає ON DELETE CASCADE. */
    @Transactional
    public void delete(UUID adminId, UUID userId) {
        User user = target(adminId, userId);
        keepLastAdmin(user);
        users.delete(user);
        audit.log(adminId, "USER_DELETED", userId.toString());
    }

    private User target(UUID adminId, UUID userId) {
        if (adminId.equals(userId)) {
            throw new ApiException(HttpStatus.CONFLICT, "You cannot change your own account");
        }
        return users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
    }

    private void keepLastAdmin(User user) {
        if (user.getRole() == Role.ADMIN && !user.isBlocked()
                && users.countByRoleAndBlockedFalse(Role.ADMIN) <= 1) {
            throw new ApiException(HttpStatus.CONFLICT, "Cannot remove the last active administrator");
        }
    }
}
