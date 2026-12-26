package com.ecotrack.auth;

import com.ecotrack.api.ApiModels.OperatorResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;

@Service
public class OperatorService {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;

    public OperatorService(JdbcTemplate jdbc, PasswordEncoder passwordEncoder) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
    }

    public Optional<OperatorResponse> findByEmail(String email) {
        return jdbc.query(
            "SELECT id, full_name, email FROM operators WHERE email = ?",
            (result, row) -> new OperatorResponse(
                result.getLong("id"),
                result.getString("full_name"),
                result.getString("email")),
            normalizeEmail(email))
            .stream()
            .findFirst();
    }

    @Transactional
    public OperatorResponse register(String name, String email, String password) {
        String normalizedEmail = normalizeEmail(email);
        jdbc.update(
            "INSERT INTO operators (full_name, email, password_hash) VALUES (?, ?, ?)",
            name.trim(),
            normalizedEmail,
            passwordEncoder.encode(password));
        return findByEmail(normalizedEmail)
            .orElseThrow(() -> new IllegalStateException("The operator account was not created."));
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
