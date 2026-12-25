package moodtrace.admin;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import moodtrace.auth.Role;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
public class AdminUserController {
    public record RoleRequest(@NotNull Role role) {}
    public record StatusRequest(@NotNull Boolean blocked) {}

    private final AdminUserService service;

    @GetMapping
    public AdminUserService.UserPage list(@RequestParam(defaultValue = "") String query,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "20") int size) {
        return service.list(query, page, size);
    }

    @PutMapping("/{id}/role")
    public AdminUserService.UserView role(@AuthenticationPrincipal UUID adminId, @PathVariable UUID id,
                                          @Valid @RequestBody RoleRequest req) {
        return service.changeRole(adminId, id, req.role());
    }

    @PutMapping("/{id}/status")
    public AdminUserService.UserView status(@AuthenticationPrincipal UUID adminId, @PathVariable UUID id,
                                            @Valid @RequestBody StatusRequest req) {
        return service.setBlocked(adminId, id, req.blocked());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal UUID adminId, @PathVariable UUID id) {
        service.delete(adminId, id);
    }
}
