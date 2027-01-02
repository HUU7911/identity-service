package com.api.identity.service;

import com.api.identity.dto.request.*;
import com.api.identity.entity.*;
import com.api.identity.exception.AppException;
import com.api.identity.exception.ErrorCode;
import com.api.identity.repository.*;
import com.api.identity.repository.httpclient.*;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthenticationServiceTest {

    @Mock UserRepository userRepository;
    @Mock InvalidateTokenRepository invalidateTokenRepository;
    @Mock OutboundIdentityClient outboundIdentityClient;
    @Mock OutboundUserClient outboundUserClient;
    @Mock RoleRepository roleRepository;
    @Mock PasswordEncoder passwordEncoder;
    @InjectMocks AuthenticationService service;

    User user;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "SIGNER_KEY", "test-signer-key-with-at-least-32-bytes-123456");
        ReflectionTestUtils.setField(service, "validateDuration", 3600);
        ReflectionTestUtils.setField(service, "refreshableDuration", 7200);

        Permission read = Permission.builder().name("USER_READ").build();
        Role admin = Role.builder().name("ADMIN").permissions(Set.of(read)).build();
        user = User.builder().id("u1").username("john").password("hash").roles(Set.of(admin)).build();
    }

    private String login() {
        when(userRepository.findByUsername("john")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("secret", "hash")).thenReturn(true);
        return service.authenticate(new AuthenticationRequest("john", "secret")).getToken();
    }

    private boolean isValid(String token) {
        return service.introspect(IntrospectRequest.builder().token(token).build()).isValid();
    }

    @Test
    void authenticateReturnsTokenWithSubjectAndScope() throws Exception {
        var claims = SignedJWT.parse(login()).getJWTClaimsSet();

        assertThat(claims.getSubject()).isEqualTo("u1");
        assertThat(claims.getStringClaim("scope")).isEqualTo("ROLE_ADMIN USER_READ");
        assertThat(claims.getJWTID()).isNotBlank();
    }

    @Test
    void authenticateRejectsUnknownUser() {
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.authenticate(new AuthenticationRequest("ghost", "x")))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.USER_NOT_EXISTS));
    }

    @Test
    void authenticateRejectsWrongPassword() {
        when(userRepository.findByUsername("john")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("bad", "hash")).thenReturn(false);

        assertThatThrownBy(() -> service.authenticate(new AuthenticationRequest("john", "bad")))
                .isInstanceOf(AppException.class);
    }

    @Test
    void introspectAcceptsFreshToken() {
        assertThat(isValid(login())).isTrue();
    }

    @Test
    void introspectRejectsBadTokens() {
        String token = login();

        assertThat(isValid(null)).isFalse();
        assertThat(isValid(" ")).isFalse();
        assertThat(isValid("not-a-jwt")).isFalse();
        assertThat(isValid(token.substring(0, token.lastIndexOf('.') + 1) + "AAAA")).isFalse();
    }

    @Test
    void introspectRejectsExpiredAndRevokedTokens() {
        ReflectionTestUtils.setField(service, "validateDuration", -10);
        assertThat(isValid(login())).isFalse();

        ReflectionTestUtils.setField(service, "validateDuration", 3600);
        String token = login();
        when(invalidateTokenRepository.existsById(any())).thenReturn(true);
        assertThat(isValid(token)).isFalse();
    }

    @Test
    void logoutRevokesToken() {
        service.logout(LogoutRequest.builder().token(login()).build());

        verify(invalidateTokenRepository).save(any(InvalidateToken.class));
    }

    @Test
    void logoutIgnoresUnusableToken() {
        service.logout(LogoutRequest.builder().token("garbage").build());

        verify(invalidateTokenRepository, never()).save(any());
    }

    @Test
    void refreshWorksForExpiredTokenAndRevokesIt() throws Exception {
        ReflectionTestUtils.setField(service, "validateDuration", -10);
        String old = login();
        ReflectionTestUtils.setField(service, "validateDuration", 3600);
        when(userRepository.findById("u1")).thenReturn(Optional.of(user));

        var result = service.refreshToken(RefreshTokenRequest.builder().token(old).build());

        assertThat(result.getToken()).isNotEqualTo(old);
        verify(invalidateTokenRepository).save(any(InvalidateToken.class));
    }

    @Test
    void refreshRejectsTokenOutsideRefreshWindow() {
        String token = login();
        ReflectionTestUtils.setField(service, "refreshableDuration", 0);

        assertThatThrownBy(() -> service.refreshToken(RefreshTokenRequest.builder().token(token).build()))
                .isInstanceOf(AppException.class);
    }

    @Test
    void refreshRejectsDeletedUser() {
        String token = login();
        when(userRepository.findById("u1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.refreshToken(RefreshTokenRequest.builder().token(token).build()))
                .isInstanceOf(AppException.class);
    }
}