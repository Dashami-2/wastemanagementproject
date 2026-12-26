package com.ecotrack;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Map;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OperationsIntegrationTest {
    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void registrationRejectsPasswordsExceedingBcryptByteLimit() throws Exception {
        mvc.perform(post("/api/auth/register")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "name", "Test Operator",
                    "email", "long-password@test.local",
                    "password", "\uD83D\uDD12".repeat(19)))))
            .andExpect(status().isBadRequest());
    }

    @Test
    void operatorCanRegisterAndPersistBinCollectionWorkflow() throws Exception {
        mvc.perform(get("/api/bins"))
            .andExpect(status().isUnauthorized());

        MvcResult registration = mvc.perform(post("/api/auth/register")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"name":"Test Operator","email":"operator@test.local","password":"safe-pass-123"}
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Test Operator"))
            .andReturn();

        MockHttpSession session = (MockHttpSession) registration.getRequest().getSession(false);
        mvc.perform(get("/api/bins").session(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(6)));

        mvc.perform(post("/api/auth/login")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"email":"operator@test.local","password":"wrong-password"}
                    """))
            .andExpect(status().isUnauthorized());

        String storedPassword = jdbc.queryForObject(
            "SELECT password_hash FROM operators WHERE email = ?",
            String.class,
            "operator@test.local");
        org.junit.jupiter.api.Assertions.assertNotEquals("safe-pass-123", storedPassword);

        mvc.perform(post("/api/bins")
                .session(session)
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"id":"BIN-TEST-1","location":"Test Market","category":"Organic","capacity":240,"fill":0}
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value("BIN-TEST-1"));

        mvc.perform(patch("/api/bins/BIN-TEST-1/fill")
                .session(session)
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"fill":92}
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.fill").value(92));

        JsonNode collectors = objectMapper.readTree(mvc.perform(get("/api/collectors").session(session))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString());
        long collectorId = collectors.get(0).get("id").asLong();

        MockHttpServletRequestBuilder recordCollection = post("/api/bins/BIN-TEST-1/collections")
            .session(session)
            .with(csrf())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"collectorId":%d,"weightKg":15.5}
                """.formatted(collectorId));

        mvc.perform(recordCollection)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.binId").value("BIN-TEST-1"))
            .andExpect(jsonPath("$.weightKg").value(15.5));

        mvc.perform(get("/api/dashboard").session(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalBins").value(7))
            .andExpect(jsonPath("$.pickupsToday").value(1));

        mvc.perform(get("/api/collections").session(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].binId").value("BIN-TEST-1"));
    }
}
