package com.api.identity;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ApiAuthorizationIntegrationTest extends IntegrationTestSupport {

    @Test
    void userCanReadAndUpdateOwnProfile() throws Exception {
        String name = unique();
        createUser(name);
        var token = login(name, "secret123");

        mvc.perform(get("/users/myInfor").with(path()).cookie(token))
                .andExpect(jsonPath("$.results.username").value(name))
                .andExpect(jsonPath("$.results.password").doesNotExist());

        mvc.perform(csrf(put("/users/update")).cookie(token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(userJson(name).replace("\"A\"", "\"Updated\"")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results.firstName").value("Updated"));
    }

    @Test
    void cookieAuthWithoutCsrfIsForbidden() throws Exception {
        var token = adminLogin();

        mvc.perform(post("/permission/create").with(path()).cookie(token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"X\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void duplicateEmailAndUsernameAreRejected() throws Exception {
        String name = unique();
        createUser(name);

        mvc.perform(csrf(post("/users/create")).contentType(MediaType.APPLICATION_JSON)
                        .content(userJson(name)))
                .andExpect(status().isNotFound()); // mã lỗi hiện tại là USER_NOT_EXISTS
        mvc.perform(csrf(post("/users/create")).contentType(MediaType.APPLICATION_JSON)
                        .content(userJson(name).replace("@test.com", "@other.com")))
                .andExpect(status().isBadRequest());
    }

    // LỖI HIỆN TẠI: không có validation cho mật khẩu
    @Test
    void oneCharacterPasswordIsCurrentlyAccepted() throws Exception {
        mvc.perform(csrf(post("/users/create")).contentType(MediaType.APPLICATION_JSON)
                        .content(userJson(unique()).replace("secret123", "1")))
                .andExpect(status().isOk());
    }

    @Test
    void normalUserCannotUseAdminEndpoints() throws Exception {
        String name = unique();
        String id = createUser(name);
        var token = login(name, "secret123");

        for (String url : new String[]{"/users", "/roles", "/permission"}) {
            mvc.perform(get(url).with(path()).cookie(token)).andExpect(status().isForbidden());
        }
        mvc.perform(csrf(post("/internal/users/create")).cookie(token)
                        .contentType(MediaType.APPLICATION_JSON).content(userJson(unique())))
                .andExpect(status().isForbidden());

        // LỖI HIỆN TẠI: @PreAuthorize bị từ chối trả 400 thay vì 403
        mvc.perform(get("/users/" + id).with(path()).cookie(token))
                .andExpect(status().isBadRequest());
        mvc.perform(csrf(delete("/users/delete/" + id)).cookie(token))
                .andExpect(status().isBadRequest());
    }

    @Test
    void adminManagesUsers() throws Exception {
        var admin = adminLogin();
        String id = createUser(unique());

        mvc.perform(get("/users/" + id).with(path()).cookie(admin))
                .andExpect(status().isOk());
        mvc.perform(get("/users").param("page", "0").param("size", "5").with(path()).cookie(admin))
                .andExpect(jsonPath("$.results.pageSize").value(5))
                .andExpect(jsonPath("$.results.data").isNotEmpty());
        // LỖI HIỆN TẠI: page mặc định là 10
        mvc.perform(get("/users").with(path()).cookie(admin))
                .andExpect(jsonPath("$.results.currentPage").value(10));
        mvc.perform(csrf(post("/internal/users/create")).cookie(admin)
                        .contentType(MediaType.APPLICATION_JSON).content(userJson(unique())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results.roles").isEmpty()); // role STAFF chưa được khởi tạo
        mvc.perform(csrf(delete("/users/delete/" + id)).cookie(admin))
                .andExpect(status().isOk());
        mvc.perform(get("/users/" + id).with(path()).cookie(admin))
                .andExpect(status().isBadRequest());
    }

    @Test
    void adminManagesPermissionsAndRoles() throws Exception {
        String bearer = "Bearer " + adminLogin().getValue();
        String permission = "P_" + unique();
        String role = "R_" + unique();

        mvc.perform(post("/permission/create").with(path()).header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"%s\",\"description\":\"d\"}".formatted(permission)))
                .andExpect(jsonPath("$.results.name").value(permission));
        mvc.perform(post("/roles/create").with(path()).header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"%s\",\"permissions\":[\"%s\"]}".formatted(role, permission)))
                .andExpect(jsonPath("$.results.permissions[0].name").value(permission));

        mvc.perform(get("/roles").with(path()).header("Authorization", bearer))
                .andExpect(status().isOk());
        mvc.perform(get("/permission").with(path()).header("Authorization", bearer))
                .andExpect(status().isOk());

        mvc.perform(delete("/roles/delete/" + role).with(path()).header("Authorization", bearer))
                .andExpect(status().isOk());
        mvc.perform(delete("/permission/delete/" + permission).with(path()).header("Authorization", bearer))
                .andExpect(status().isOk());
    }
}