package com.company.aifactory.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

/** Request/response contracts for authentication, profile and administration. */
public final class UserDtos {

    private UserDtos() {}

    static final String PASSWORD_RULE = "^(?=.*[A-Za-z])(?=.*\\d).{8,100}$";
    static final String PASSWORD_MESSAGE = "must be 8-100 characters with at least one letter and one digit";

    public record RegisterRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Pattern(regexp = PASSWORD_RULE, message = PASSWORD_MESSAGE) String password,
            @NotBlank @Size(max = 100) String firstName,
            @NotBlank @Size(max = 100) String lastName) {}

    public record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {}

    public record RefreshRequest(@NotBlank String refreshToken) {}

    public record TokenResponse(String accessToken, String refreshToken, long expiresInSeconds, UserResponse user) {}

    public record UserResponse(UUID id, String email, String firstName, String lastName, String role,
                               boolean enabled, Instant createdAt) {
        public static UserResponse from(User u) {
            return new UserResponse(u.getId(), u.getEmail(), u.getFirstName(), u.getLastName(),
                    u.getRole().name(), u.isEnabled(), u.getCreatedAt());
        }
    }

    public record UpdateProfileRequest(@NotBlank @Size(max = 100) String firstName,
                                       @NotBlank @Size(max = 100) String lastName) {}

    public record ChangePasswordRequest(@NotBlank String currentPassword,
                                        @NotBlank @Pattern(regexp = PASSWORD_RULE, message = PASSWORD_MESSAGE) String newPassword) {}

    public record AdminUpdateUserRequest(Boolean enabled, @Pattern(regexp = "USER|ADMIN") String role) {}

    public record AdminStats(long users, long projects, long workflows, long completedWorkflows,
                             long llmCalls, long llmFailures, long tokensInput, long tokensOutput,
                             long knowledgeDocuments) {}
}
