package com.company.aifactory.user;

import com.company.aifactory.audit.AuditService;
import com.company.aifactory.config.AppProperties;
import com.company.aifactory.exception.ApiException;
import com.company.aifactory.security.JwtService;
import com.company.aifactory.user.UserDtos.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
public class AuthService {

    private static final String BAD_CREDENTIALS = "Invalid email or password";

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final AppProperties.Security props;
    private final AuditService audit;

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt,
                       AppProperties properties, AuditService audit) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.props = properties.security();
        this.audit = audit;
    }

    @Transactional
    public TokenResponse register(RegisterRequest request) {
        if (!props.registrationEnabled()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "REGISTRATION_DISABLED", "Registration is disabled");
        }
        String email = request.email().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("An account already exists for this email");
        }
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(encoder.encode(request.password()));
        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName().trim());
        user.setRole(User.Role.USER);
        users.save(user);
        audit.record(user.getId(), "USER_REGISTERED", "USER", user.getId(), null);
        return tokens(user);
    }

    /** Login with a lock after too many failures. Errors never reveal whether the email exists. */
    @Transactional(noRollbackFor = ApiException.class)
    public TokenResponse login(LoginRequest request) {
        User user = users.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(() -> ApiException.unauthorized(BAD_CREDENTIALS));
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(Instant.now())) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "ACCOUNT_LOCKED",
                    "Too many failed attempts, try again later");
        }
        if (!encoder.matches(request.password(), user.getPasswordHash())) {
            user.setFailedAttempts(user.getFailedAttempts() + 1);
            if (user.getFailedAttempts() >= props.maxFailedLogins()) {
                user.setLockedUntil(Instant.now().plus(Duration.ofMinutes(props.lockMinutes())));
                user.setFailedAttempts(0);
            }
            users.save(user);
            throw ApiException.unauthorized(BAD_CREDENTIALS);
        }
        if (!user.isEnabled()) {
            throw ApiException.unauthorized(BAD_CREDENTIALS);
        }
        user.setFailedAttempts(0);
        user.setLockedUntil(null);
        users.save(user);
        audit.record(user.getId(), "USER_LOGIN", "USER", user.getId(), null);
        return tokens(user);
    }

    @Transactional(readOnly = true)
    public TokenResponse refresh(RefreshRequest request) {
        UUID userId;
        try {
            userId = jwt.parseRefreshToken(request.refreshToken());
        } catch (JwtException | IllegalArgumentException e) {
            throw ApiException.unauthorized("Invalid refresh token");
        }
        User user = users.findById(userId)
                .filter(User::isEnabled)
                .orElseThrow(() -> ApiException.unauthorized("Invalid refresh token"));
        return tokens(user);
    }

    private TokenResponse tokens(User user) {
        return new TokenResponse(jwt.accessToken(user), jwt.refreshToken(user), jwt.accessTtlSeconds(),
                UserResponse.from(user));
    }
}
