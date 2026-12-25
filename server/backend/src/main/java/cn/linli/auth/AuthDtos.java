package cn.linli.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public final class AuthDtos {
    private static final String USERNAME_PATTERN = "[^\\p{C}\\p{Z}]{1,32}";
    private static final String USERNAME_MESSAGE = "请输入 1～32 个可见字符";

    private AuthDtos() { }

    public record RegisterRequest(
        @NotBlank(message = "请输入用户名") @Pattern(regexp = USERNAME_PATTERN, message = USERNAME_MESSAGE) String username,
        @NotBlank @Size(min = 8, max = 64, message = "长度需为8至64个字符") String password,
        @NotBlank @Size(max = 32) String nickname,
        @NotBlank @Size(max = 32) String building,
        @NotBlank @Size(max = 32) String unit,
        @NotBlank @Size(max = 32) String room
    ) { }

    public record LoginRequest(
        @NotBlank(message = "请输入用户名") @Pattern(regexp = USERNAME_PATTERN, message = USERNAME_MESSAGE) String username,
        @NotBlank @Size(min = 8, max = 64) String password
    ) { }

    public record UserSummary(long id, String username, String nickname, String role) { }
    public record LoginResponse(String accessToken, String tokenType, long expiresIn,
                                Instant expiresAt, UserSummary user) { }
    public record MyProfile(long id, String username, String nickname, String role,
                            String building, String unit, String room) { }
}
