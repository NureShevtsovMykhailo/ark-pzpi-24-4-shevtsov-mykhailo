package moodtrace.auth;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import moodtrace.auth.AuthDtos.AuthResponse;
import moodtrace.auth.AuthDtos.LoginRequest;
import moodtrace.auth.AuthDtos.RegisterRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest req) {
        return authService.register(req);
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest req) {
        return authService.login(req);
    }
}