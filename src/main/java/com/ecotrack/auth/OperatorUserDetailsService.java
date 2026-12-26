package com.ecotrack.auth;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Locale;

@Service
public class OperatorUserDetailsService implements UserDetailsService {
    private final JdbcTemplate jdbc;

    public OperatorUserDetailsService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        return jdbc.query(
            "SELECT email, password_hash FROM operators WHERE email = ?",
            (result, row) -> User.withUsername(result.getString("email"))
                .password(result.getString("password_hash"))
                .roles("OPERATOR")
                .build(),
            email.trim().toLowerCase(Locale.ROOT))
            .stream()
            .findFirst()
            .orElseThrow(() -> new UsernameNotFoundException("Operator account not found."));
    }
}
