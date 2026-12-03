package com.arms;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Attempts a user might make to cheat the system. Every one must fail. */
@SpringBootTest
@AutoConfigureMockMvc
class SecurityAttackTest {

    private static final String TEST_SECRET = "test-secret-test-secret-test-secret-123456";

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;

    private static RequestPostProcessor fromIp(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }

    private static String b64(String s) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }

    private long registerUser() throws Exception {
        String email = "u-" + UUID.randomUUID().toString().substring(0, 8) + "@test.com";
        String res = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"U\",\"email\":\"%s\",\"password\":\"password123\"}".formatted(email)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("id").asLong();
    }

    @Test
    void unsignedAlgNoneTokenClaimingAdminIsRejected() throws Exception {
        long id = registerUser();
        String token = b64("{\"alg\":\"none\",\"typ\":\"JWT\"}") + "." + b64("{\"sub\":\"" + id + "\",\"role\":\"ADMIN\"}") + ".";
        mvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenSignedWithAnotherSecretIsRejected() throws Exception {
        long id = registerUser();
        String token = Jwts.builder().subject(String.valueOf(id)).claim("role", "ADMIN")
                .signWith(Keys.hmacShaKeyFor("another-secret-another-secret-another-secret".getBytes(StandardCharsets.UTF_8)))
                .compact();
        mvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiredTokenIsRejected() throws Exception {
        long id = registerUser();
        Instant past = Instant.now().minusSeconds(3600);
        String token = Jwts.builder().subject(String.valueOf(id)).claim("role", "USER")
                .issuedAt(Date.from(past.minusSeconds(60))).expiration(Date.from(past))
                .signWith(Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void validTokenWithForgedAdminRoleClaimStillUsesDatabaseRole() throws Exception {
        // Even a correctly signed token that says ADMIN does not help: the role comes from the database.
        long id = registerUser();
        String token = Jwts.builder().subject(String.valueOf(id)).claim("role", "ADMIN")
                .expiration(Date.from(Instant.now().plusSeconds(600)))
                .signWith(Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();
        mvc.perform(put("/api/admin/users/" + id + "/grant").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void userCannotWriteToTheirOwnProfile() throws Exception {
        long id = registerUser();
        String token = Jwts.builder().subject(String.valueOf(id))
                .expiration(Date.from(Instant.now().plusSeconds(600)))
                .signWith(Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();
        mvc.perform(put("/api/me").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"accessStatus\":\"ACTIVE\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isMethodNotAllowed());
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.accessStatus").value("NOT_GRANTED"));
    }

    @Test
    void passwordOver72BytesIsA400NotA500() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"L\",\"email\":\"long@test.com\",\"password\":\"%s\"}".formatted("é".repeat(72))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("PASSWORD_TOO_LONG"));
    }

    @Test
    void guessingTheAdminCodeIsBlockedAfterTooManyFailures() throws Exception {
        RequestPostProcessor attacker = fromIp("10.9.9.9");
        for (int i = 0; i < 10; i++) {
            mvc.perform(post("/api/auth/register").with(attacker).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"A\",\"email\":\"guess%d@test.com\",\"password\":\"password123\",\"adminCode\":\"guess%d\"}"
                                    .formatted(i, i)))
                    .andExpect(status().isForbidden());
        }
        // Blocked now, even with the right code
        mvc.perform(post("/api/auth/register").with(attacker).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"A\",\"email\":\"guess-final@test.com\",\"password\":\"password123\",\"adminCode\":\"test-admin-code\"}"))
                .andExpect(status().isTooManyRequests());
        // Another client is not affected
        mvc.perform(post("/api/auth/register").with(fromIp("10.1.1.1")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"A\",\"email\":\"real-admin@test.com\",\"password\":\"password123\",\"adminCode\":\"test-admin-code\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void guessingPasswordsIsBlockedAfterTooManyFailures() throws Exception {
        RequestPostProcessor attacker = fromIp("10.8.8.8");
        for (int i = 0; i < 10; i++) {
            mvc.perform(post("/api/auth/login").with(attacker).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"victim@test.com\",\"password\":\"wrong%d\"}".formatted(i)))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/auth/login").with(attacker).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"victim@test.com\",\"password\":\"anything\"}"))
                .andExpect(status().isTooManyRequests());
    }
}
