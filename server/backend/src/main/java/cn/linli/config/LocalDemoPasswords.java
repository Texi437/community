package cn.linli.config;

import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.regex.Pattern;

final class LocalDemoPasswords implements PasswordEncoder {
    private static final Pattern LEGACY = Pattern.compile("[$]2[aby][$][0-9]{2}[$][./A-Za-z0-9]{53}");

    @Override
    public String encode(CharSequence password) {
        return password.toString();
    }

    @Override
    public boolean matches(CharSequence input, String stored) {
        // 迁移中断时，旧摘要不能直接当作登录密码。
        if (stored == null || LEGACY.matcher(stored).matches()) return false;
        return MessageDigest.isEqual(input.toString().getBytes(StandardCharsets.UTF_8),
                stored.getBytes(StandardCharsets.UTF_8));
    }
}
