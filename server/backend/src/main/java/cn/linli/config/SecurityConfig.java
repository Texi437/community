package cn.linli.config;

import cn.linli.auth.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import java.time.Clock;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder(@Value("${linli.local.demo.passwords:false}") boolean localDemo,
                                    @Value("${spring.datasource.url:}") String url) {
        if (!localDemo) return new BCryptPasswordEncoder(12);
        if (!url.startsWith("jdbc:mysql://127.0.0.1:")) {
            throw new IllegalStateException("演示密码仅支持本机数据库");
        }
        return new LocalDemoPasswords();
    }

    @Bean
    Clock clock() { return Clock.systemUTC(); }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AuthService service,
                                            ObjectMapper json, Clock clock) throws Exception {
        // Only explicit Authorization headers authenticate requests; no cookies or HTTP sessions.
        return http.csrf(csrf -> csrf.disable())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .requestCache(cache -> cache.disable())
            .formLogin(form -> form.disable())
            .httpBasic(basic -> basic.disable())
            .logout(logout -> logout.disable())
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/users/me").authenticated()
                .requestMatchers(HttpMethod.PUT, "/api/users/me", "/api/users/me/interests", "/api/users/me/participation").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/fcm/recommendations").authenticated()
                .requestMatchers(HttpMethod.GET, "/api/users/me/permissions", "/api/users/me/interests", "/api/users/me/participation", "/api/users/me/activities",
                    "/api/interests/topics", "/api/activity-opportunities", "/api/venues", "/api/activities", "/api/activities/{id}", "/api/activities/{id}/participants").authenticated()
                .requestMatchers(HttpMethod.GET, "/api/residents", "/api/residents/{id}").hasAnyRole("STAFF", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/activities/{id}/review").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/activities", "/api/activities/{id}/cancel", "/api/activities/{id}/end", "/api/activities/{id}/enroll", "/api/activities/{id}/withdraw").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/auth/logout").authenticated()
                .requestMatchers("/api/admin/model/**").hasRole("ADMIN")
                .requestMatchers("/api/admin/training-samples", "/api/admin/training-samples/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/work-orders/assist").hasRole("RESIDENT")
                .requestMatchers("/api/work-orders", "/api/work-orders/**").hasAnyRole("RESIDENT", "STAFF", "ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/opportunity-board", "/api/opportunity-board/unread").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/opportunity-board/**").hasRole("RESIDENT")
                .requestMatchers("/api/venue-uses", "/api/venue-uses/**").hasAnyRole("STAFF", "ADMIN")
                .anyRequest().denyAll())
            .exceptionHandling(errors -> errors
                .authenticationEntryPoint((req, res, ex) -> SecurityErrors.write(json, res, 401, "UNAUTHENTICATED", "请先登录"))
                .accessDeniedHandler((req, res, ex) -> SecurityErrors.write(json, res, 403, "FORBIDDEN", "无权访问该资源")))
            .addFilterBefore(new AuthRateLimitFilter(json, clock), UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(new BearerTokenFilter(service, json), UsernamePasswordAuthenticationFilter.class)
            .build();
    }
}
