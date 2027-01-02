package com.api.identity;

import com.api.identity.dto.response.ExchangeTokenResponse;
import com.api.identity.dto.response.OutboundUserResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AuthenticationIntegrationTest extends IntegrationTestSupport {

    @Test
    void loginSetsCookieAndDoesNotExposeToken() throws Exception {
        mvc.perform(csrf(post("/auth/login")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"admin\"}"))
                .andExpect(status().isOk())
                .andExpect(cookie().httpOnly("ACCESS_TOKEN", true))
                .andExpect(jsonPath("$.results.authenticated").value(true))
                .andExpect(jsonPath("$.results.token").doesNotExist());
    }

    @Test
    void loginWithoutCsrfIsForbidden() throws Exception {
        mvc.perform(post("/auth/login").with(path()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"admin\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void loginWithWrongPasswordFails() throws Exception {
        mvc.perform(csrf(post("/auth/login")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"wrong\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(1005));
    }

    @Test
    void introspectReportsValidity() throws Exception {
        String token = adminLogin().getValue();

        mvc.perform(csrf(post("/auth/introspect")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"%s\"}".formatted(token)))
                .andExpect(jsonPath("$.results.valid").value(true));
    }

    @Test
    void logoutRevokesTokenAndClearsCookie() throws Exception {
        var token = adminLogin();

        mvc.perform(csrf(post("/auth/logout")).cookie(token))
                .andExpect(status().isOk())
                .andExpect(cookie().maxAge("ACCESS_TOKEN", 0));

        mvc.perform(get("/users/myInfor").with(path()).cookie(token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutWithoutCookieSucceeds() throws Exception {
        mvc.perform(csrf(post("/auth/logout"))).andExpect(status().isOk());
    }

    @Test
    void refreshRotatesTokenAndOldOneCannotBeReused() throws Exception {
        var old = adminLogin();

        var fresh = mvc.perform(csrf(post("/auth/refresh")).cookie(old))
                .andExpect(status().isOk())
                .andReturn().getResponse().getCookie("ACCESS_TOKEN");
        assertThat(fresh.getValue()).isNotEqualTo(old.getValue());

        mvc.perform(csrf(post("/auth/refresh")).cookie(old)).andExpect(status().isUnauthorized());
    }

    @Test
    void refreshWithoutCookieIsUnauthorized() throws Exception {
        mvc.perform(csrf(post("/auth/refresh"))).andExpect(status().isUnauthorized());
    }

    @Test
    void googleLoginCreatesUserOnceAndSetsCookie() throws Exception {
        String name = unique();
        when(identityClient.exchangeToken(any()))
                .thenReturn(ExchangeTokenResponse.builder().accessToken("g-token").build());
        when(userClient.getUserInfo("json", "g-token")).thenReturn(OutboundUserResponse.builder()
                .name(name).email(name + "@gmail.com").givenName("G").familyName("F").build());

        for (int i = 0; i < 2; i++) {
            mvc.perform(csrf(post("/auth/outbound/identity")).param("code", "abc"))
                    .andExpect(status().isOk())
                    .andExpect(cookie().exists("ACCESS_TOKEN"));
        }
    }

    @Test
    void protectedEndpointRejectsMissingOrBadToken() throws Exception {
        mvc.perform(get("/users/myInfor").with(path()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(1006));
        mvc.perform(get("/users/myInfor").with(path()).header("Authorization", "Bearer garbage"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/users/myInfor").with(path()).header("Authorization", "Basic abc"))
                .andExpect(status().isUnauthorized());
    }
}