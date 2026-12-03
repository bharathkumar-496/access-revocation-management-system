package com.arms.service;

import com.arms.dto.AuthResponse;
import com.arms.dto.LoginRequest;
import com.arms.dto.RegisterRequest;
import com.arms.dto.UserResponse;
import com.arms.entity.AccessStatus;
import com.arms.entity.Role;
import com.arms.entity.User;
import com.arms.exception.ApiException;
import com.arms.repository.UserRepository;
import com.arms.security.FailedAttemptLimiter;
import com.arms.security.JwtService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final String adminSignupCode;
    private final String dummyHash;
    private final FailedAttemptLimiter limiter;

    /** BCrypt only uses the first 72 bytes of a password, so longer ones are refused. */
    private static final int MAX_PASSWORD_BYTES = 72;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService,
                       FailedAttemptLimiter limiter,
                       @Value("${app.admin.signup-code}") String adminSignupCode) {
        this.limiter = limiter;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.adminSignupCode = adminSignupCode == null ? "" : adminSignupCode.trim();
        this.dummyHash = passwordEncoder.encode("timing-equaliser");
    }

    /**
     * Creates a USER with status NOT_GRANTED, or an ADMIN (status ACTIVE) when a valid admin
     * signup code is given. The request has no role/status field, so a client cannot choose them.
     * Email is unique, so a revoked user cannot re-register to get a fresh status.
     */
    @Transactional
    public UserResponse register(RegisterRequest req, String clientIp) {
        String email = normaliseEmail(req.email());
        if (req.password().getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PASSWORD_TOO_LONG",
                    "Password is too long (max 72 bytes; accented letters and symbols count as 2-4)");
        }
        Role role = resolveRole(req.adminCode(), clientIp);

        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "An account with this email already exists");
        }

        AccessStatus initialStatus = role == Role.ADMIN ? AccessStatus.ACTIVE : AccessStatus.NOT_GRANTED;
        User user = new User(req.name().trim(), email, passwordEncoder.encode(req.password()), role, initialStatus);
        return UserResponse.from(userRepository.save(user));
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest req, String clientIp) {
        String key = "login:" + clientIp;
        limiter.check(key);
        User user = userRepository.findByEmailIgnoreCase(normaliseEmail(req.email())).orElse(null);
        // Always run one BCrypt check so response time does not reveal whether the email exists.
        String hash = user != null ? user.getPasswordHash() : dummyHash;
        boolean tooLong = req.password().getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES;
        boolean matches = !tooLong && passwordEncoder.matches(req.password(), hash);
        if (user == null || !matches) {
            limiter.recordFailure(key);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "BAD_CREDENTIALS", "Invalid email or password");
        }
        return new AuthResponse(jwtService.generateToken(user), "Bearer", jwtService.getExpirySeconds(),
                UserResponse.from(user));
    }

    private Role resolveRole(String adminCode, String clientIp) {
        if (adminCode == null || adminCode.isBlank()) {
            return Role.USER;
        }
        String key = "admin-code:" + clientIp;
        limiter.check(key);
        if (adminSignupCode.isEmpty()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ADMIN_SIGNUP_DISABLED", "Admin signup is disabled");
        }
        boolean valid = MessageDigest.isEqual(
                adminCode.trim().getBytes(StandardCharsets.UTF_8),
                adminSignupCode.getBytes(StandardCharsets.UTF_8));
        if (!valid) {
            limiter.recordFailure(key);
            throw new ApiException(HttpStatus.FORBIDDEN, "INVALID_ADMIN_CODE", "Invalid admin signup code");
        }
        return Role.ADMIN;
    }

    private static String normaliseEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
