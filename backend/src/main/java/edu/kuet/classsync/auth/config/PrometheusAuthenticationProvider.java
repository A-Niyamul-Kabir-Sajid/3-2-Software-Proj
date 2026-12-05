package edu.kuet.classsync.auth.config;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.AuthenticationException;

final class PrometheusAuthenticationProvider implements AuthenticationProvider {

    private final String username;
    private final String password;

    PrometheusAuthenticationProvider(String username, String password) {
        this.username = username;
        this.password = password;
    }

    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {
        String suppliedUsername = authentication.getName();
        String suppliedPassword = authentication.getCredentials() == null
                ? ""
                : authentication.getCredentials().toString();
        if (password.isBlank()
                || !matches(username, suppliedUsername)
                || !matches(password, suppliedPassword)) {
            throw new BadCredentialsException("Invalid Prometheus credentials");
        }
        return UsernamePasswordAuthenticationToken.authenticated(
                username, null, List.of(new SimpleGrantedAuthority("ROLE_PROMETHEUS")));
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }

    private static boolean matches(String expected, String actual) {
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8));
    }
}
