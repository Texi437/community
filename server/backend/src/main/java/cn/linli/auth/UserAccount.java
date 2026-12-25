package cn.linli.auth;

// Persistence-only model. Never returned by a controller.
public record UserAccount(long id, String username, String storedPassword,
                         String nickname, String role, String status) {
    @Override
    public String toString() {
        return "UserAccount[id=" + id + ", role=" + role + ", status=" + status + "]";
    }
}
