package com.arms;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** End-to-end checks for the demo checklist in the build plan. */
@SpringBootTest
@AutoConfigureMockMvc
class AccessRevocationFlowTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;

    private String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@test.com";
    }

    private ResultActions register(String email, String adminCode) throws Exception {
        String body = adminCode == null
                ? "{\"name\":\"T\",\"email\":\"%s\",\"password\":\"password123\"}".formatted(email)
                : "{\"name\":\"T\",\"email\":\"%s\",\"password\":\"password123\",\"adminCode\":\"%s\"}"
                        .formatted(email, adminCode);
        return mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private JsonNode login(String email) throws Exception {
        String res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"password123\"}".formatted(email)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(res);
    }

    private String bearer(JsonNode login) {
        return "Bearer " + login.get("token").asText();
    }

    @Test
    void fullGrantRevokeFlowUsesDatabaseStatusOnEveryRequest() throws Exception {
        String userEmail = uniqueEmail("user");
        String adminEmail = uniqueEmail("admin");
        register(userEmail, null).andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.accessStatus").value("NOT_GRANTED"));
        register(adminEmail, "test-admin-code").andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("ADMIN"));

        JsonNode userLogin = login(userEmail);
        String user = bearer(userLogin);
        String admin = bearer(login(adminEmail));
        long userId = userLogin.get("user").get("id").asLong();

        // Not granted yet: resource is blocked
        mvc.perform(get("/api/user/resource").header("Authorization", user))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error").value("ACCESS_NOT_GRANTED"));

        // Admin grants
        mvc.perform(put("/api/admin/users/" + userId + "/grant").header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.accessStatus").value("ACTIVE"));
        mvc.perform(get("/api/me").header("Authorization", user))
                .andExpect(jsonPath("$.accessStatus").value("ACTIVE"));
        mvc.perform(get("/api/user/resource").header("Authorization", user)).andExpect(status().isOk());

        // Admin revokes; the SAME token is now refused
        mvc.perform(put("/api/admin/users/" + userId + "/revoke").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Left the batch\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.accessStatus").value("REVOKED"));
        mvc.perform(get("/api/user/resource").header("Authorization", user))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error").value("ACCESS_REVOKED"));

        // The user cannot call admin endpoints to restore themselves
        mvc.perform(put("/api/admin/users/" + userId + "/grant").header("Authorization", user))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/users").header("Authorization", user)).andExpect(status().isForbidden());

        // Re-registering with the same email (any case) is rejected
        register(userEmail.toUpperCase(), null).andExpect(status().isConflict());

        // History shows both changes, newest first, with the admin who made them
        mvc.perform(get("/api/admin/history").param("userId", String.valueOf(userId)).header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].action").value("REVOKED"))
                .andExpect(jsonPath("$[0].reason").value("Left the batch"))
                .andExpect(jsonPath("$[0].performedByEmail").value(adminEmail))
                .andExpect(jsonPath("$[1].action").value("GRANTED"));
    }

    @Test
    void roleAndStatusInRequestBodyAreIgnored() throws Exception {
        String email = uniqueEmail("sneaky");
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"S\",\"email\":\"%s\",\"password\":\"password123\",\"role\":\"ADMIN\",\"accessStatus\":\"ACTIVE\"}"
                                .formatted(email)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.accessStatus").value("NOT_GRANTED"));
    }

    @Test
    void adminSignupNeedsTheRightCode() throws Exception {
        register(uniqueEmail("a"), "wrong-code").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("INVALID_ADMIN_CODE"));
    }

    @Test
    void missingOrBadTokenGets401() throws Exception {
        mvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me").header("Authorization", "Bearer not.a.token")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/users")).andExpect(status().isUnauthorized());
    }

    @Test
    void adminCannotChangeAnotherAdminsAccess() throws Exception {
        String a1 = uniqueEmail("admin1");
        String a2 = uniqueEmail("admin2");
        register(a1, "test-admin-code");
        JsonNode second = json.readTree(register(a2, "test-admin-code").andReturn().getResponse().getContentAsString());
        mvc.perform(put("/api/admin/users/" + second.get("id").asLong() + "/revoke")
                        .header("Authorization", bearer(login(a1))))
                .andExpect(status().isBadRequest());
    }
}
