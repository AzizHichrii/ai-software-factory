package com.company.aifactory.user;

import com.company.aifactory.audit.AuditService;
import com.company.aifactory.exception.ApiException;
import com.company.aifactory.security.CurrentUser;
import com.company.aifactory.user.UserDtos.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/users/me")
public class UserController {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final AuditService audit;

    public UserController(UserRepository users, PasswordEncoder encoder, AuditService audit) {
        this.users = users;
        this.encoder = encoder;
        this.audit = audit;
    }

    @PutMapping
    @Transactional
    public UserResponse update(@Valid @RequestBody UpdateProfileRequest request) {
        User user = current();
        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName().trim());
        return UserResponse.from(users.save(user));
    }

    @PostMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        User user = current();
        if (!encoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw ApiException.badRequest("Current password is incorrect");
        }
        user.setPasswordHash(encoder.encode(request.newPassword()));
        users.save(user);
        audit.record(user.getId(), "PASSWORD_CHANGED", "USER", user.getId(), null);
    }

    @GetMapping("/activity")
    public List<Map<String, Object>> activity() {
        return audit.recent(CurrentUser.id(), 20).stream()
                .map(a -> Map.<String, Object>of(
                        "action", a.getAction(),
                        "targetType", a.getTargetType() == null ? "" : a.getTargetType(),
                        "targetId", a.getTargetId() == null ? "" : a.getTargetId().toString(),
                        "details", a.getDetails() == null ? "" : a.getDetails(),
                        "createdAt", a.getCreatedAt()))
                .toList();
    }

    private User current() {
        return users.findById(CurrentUser.id()).orElseThrow(() -> ApiException.unauthorized("Unknown user"));
    }
}
