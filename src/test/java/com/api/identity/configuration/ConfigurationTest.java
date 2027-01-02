package com.api.identity.configuration;

import com.api.identity.dto.response.IntrospectResponse;
import com.api.identity.entity.Role;
import com.api.identity.entity.User;
import com.api.identity.repository.RoleRepository;
import com.api.identity.repository.UserRepository;
import com.api.identity.service.AuthenticationService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ConfigurationTest {

    private final CookieBearerTokenResolver resolver = new CookieBearerTokenResolver();

    private MockHttpServletRequest request(String path) {
        var request = new MockHttpServletRequest();
        request.setServletPath(path);
        request.setCookies(new Cookie("ACCESS_TOKEN", "cookie-token"));
        return request;
    }

    @Test
    void cookieFlagsAreSet() {
        var config = new CookieConfig();
        ReflectionTestUtils.setField(config, "secure", true);

        var cookie = config.createAccessTokenCookie("abc", 60);

        assertThat(cookie.getValue()).isEqualTo("abc");
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.isSecure()).isTrue();
        assertThat(cookie.getSameSite()).isEqualTo("Lax");
        assertThat(cookie.getMaxAge().getSeconds()).isEqualTo(60);
        assertThat(config.clearAccessTokenCookie().getMaxAge().isZero()).isTrue();
    }

    @Test
    void resolverReadsHeaderBeforeCookie() {
        var request = request("/users/myInfor");
        assertThat(resolver.resolve(request)).isEqualTo("cookie-token");

        request.addHeader("Authorization", "Bearer header-token");
        assertThat(resolver.resolve(request)).isEqualTo("header-token");
    }

    @Test
    void resolverSkipsPublicPaths() {
        assertThat(resolver.resolve(request("/auth/login"))).isNull();
    }

    @Test
    void resolverRejectsOtherSchemes() {
        var request = request("/users/myInfor");
        request.addHeader("Authorization", "Basic abc");

        assertThatThrownBy(() -> resolver.resolve(request)).isInstanceOf(OAuth2AuthenticationException.class);
    }

    @Test
    void decoderRejectsInvalidToken() {
        var service = mock(AuthenticationService.class);
        when(service.introspect(any())).thenReturn(IntrospectResponse.builder().valid(false).build());

        assertThatThrownBy(() -> new CustomJwtDecode(service).decode("x")).isInstanceOf(BadJwtException.class);
    }

    @Test
    void entryPointWritesJson401() throws Exception {
        var response = new MockHttpServletResponse();

        new JwtAuthenticationEntrypoint().commence(
                new MockHttpServletRequest(), response, new BadCredentialsException("x"));

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("1006", "unauthenticated");
    }

    @Test
    void initCreatesRolesAndAdminOnce() throws Exception {
        var encoder = mock(PasswordEncoder.class);
        var users = mock(UserRepository.class);
        var roles = mock(RoleRepository.class);
        when(users.findByUsername("admin")).thenReturn(Optional.empty());
        when(roles.save(any(Role.class))).thenAnswer(i -> i.getArgument(0));
        when(encoder.encode("admin")).thenReturn("hash");

        var runner = new ApplicationInitConfig(encoder).initApplicationRunner(users, roles);
        runner.run(new DefaultApplicationArguments());

        var captor = ArgumentCaptor.forClass(User.class);
        verify(users).save(captor.capture());
        assertThat(captor.getValue().getRoles()).extracting(Role::getName).containsExactly("ADMIN");
        verify(roles, times(2)).save(any());

        clearInvocations(users, roles);
        when(users.findByUsername("admin")).thenReturn(Optional.of(new User()));
        runner.run(new DefaultApplicationArguments());

        verify(users, never()).save(any());
        verify(roles, never()).save(any());
    }
}