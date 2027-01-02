package com.api.identity;

import com.api.identity.repository.httpclient.OutboundIdentityClient;
import com.api.identity.repository.httpclient.OutboundUserClient;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
public abstract class IntegrationTestSupport {

    @Autowired protected MockMvc mvc;
    @MockitoBean protected OutboundIdentityClient identityClient;
    @MockitoBean protected OutboundUserClient userClient;

    // MockMvc không tự đặt servletPath, trong khi CookieBearerTokenResolver cần nó
    protected static RequestPostProcessor path() {
        return request -> {
            request.setServletPath(request.getRequestURI());
            return request;
        };
    }

    /** Gắn CSRF cookie + header như trình duyệt thật. */
    protected MockHttpServletRequestBuilder csrf(MockHttpServletRequestBuilder builder) throws Exception {
        var response = mvc.perform(get("/auth/csrf").with(path())).andReturn().getResponse();
        String token = JsonPath.read(response.getContentAsString(), "$.token");
        return builder.with(path())
                .cookie(response.getCookie("XSRF-TOKEN"))
                .header("X-XSRF-TOKEN", token);
    }

    protected static String unique() {
        return "u" + UUID.randomUUID().toString().substring(0, 8);
    }

    protected static String userJson(String name) {
        return """
                {"username":"%s","password":"secret123","firstName":"A","lastName":"B",
                 "email":"%s@test.com","birthDate":"2000-01-01"}""".formatted(name, name);
    }

    protected String createUser(String name) throws Exception {
        var body = mvc.perform(csrf(post("/users/create"))
                        .contentType(MediaType.APPLICATION_JSON).content(userJson(name)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.results.id");
    }

    protected Cookie login(String username, String password) throws Exception {
        return mvc.perform(csrf(post("/auth/login"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getCookie("ACCESS_TOKEN");
    }

    protected Cookie adminLogin() throws Exception {
        return login("admin", "admin");
    }
}