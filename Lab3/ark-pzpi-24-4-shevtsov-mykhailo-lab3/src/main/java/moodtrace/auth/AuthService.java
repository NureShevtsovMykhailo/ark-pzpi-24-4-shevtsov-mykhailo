package moodtrace.auth;

import lombok.RequiredArgsConstructor;
import moodtrace.auth.AuthDtos.AuthResponse;
import moodtrace.auth.AuthDtos.LoginRequest;
import moodtrace.auth.AuthDtos.RegisterRequest;
import moodtrace.common.ApiException;
import moodtrace.common.JwtService;
import moodtrace.consent.Consent;
import moodtrace.consent.ConsentRepository;
import moodtrace.consent.ConsentType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository users;
    private final ConsentRepository consents;
    private final PasswordEncoder encoder;
    private final JwtService jwt;

    /** Для лабораторної: ролі видаються за email зі списків у application.yml. */
    @Value("${app.researcher-emails:}")
    private List<String> researcherEmails = List.of();

    @Value("${app.admin-emails:}")
    private List<String> adminEmails = List.of();

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String email = req.email().trim().toLowerCase();
        if (users.existsByEmail(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "Email already registered");
        }
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(encoder.encode(req.password()));
        if (adminEmails.contains(email)) {
            user.setRole(Role.ADMIN);
        } else if (researcherEmails.contains(email)) {
            user.setRole(Role.RESEARCHER);
        }
        users.save(user);

        // п'ять окремих згод, усі вимкнені за замовчуванням
        for (ConsentType type : ConsentType.values()) {
            Consent consent = new Consent();
            consent.setUser(user);
            consent.setType(type);
            consent.setGranted(false);
            consents.save(consent);
        }
        return new AuthResponse(jwt.generate(user), user.getId(), user.getRole());
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest req) {
        User user = users.findByEmail(req.email().trim().toLowerCase())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid credentials"));
        if (!encoder.matches(req.password(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }
        if (user.isBlocked()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Account is blocked");
        }
        return new AuthResponse(jwt.generate(user), user.getId(), user.getRole());
    }
}