package com.api.identity.service;

import com.api.identity.constant.RoleDefine;
import com.api.identity.dto.request.AuthenticationRequest;
import com.api.identity.dto.request.IntrospectRequest;
import com.api.identity.dto.request.LogoutRequest;
import com.api.identity.dto.request.RefreshTokenRequest;
import com.api.identity.dto.response.AuthenticationResponse;
import com.api.identity.dto.response.ExchangeTokenResponse;
import com.api.identity.dto.response.IntrospectResponse;
import com.api.identity.dto.response.OutboundUserResponse;
import com.api.identity.entity.InvalidateToken;
import com.api.identity.entity.Role;
import com.api.identity.entity.User;
import com.api.identity.exception.AppException;
import com.api.identity.exception.ErrorCode;
import com.api.identity.repository.InvalidateTokenRepository;
import com.api.identity.repository.RoleRepository;
import com.api.identity.repository.UserRepository;
import com.api.identity.repository.httpclient.OutboundIdentityClient;
import com.api.identity.repository.httpclient.OutboundUserClient;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSObject;
import com.nimbusds.jose.Payload;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Date;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthenticationServiceTest {

    private static final String SIGNER_KEY =
            "0123456789abcdef0123456789abcdef";

    private static final String USER_ID = "user-01";
    private static final String USERNAME = "testuser";
    private static final String PASSWORD = "123456";

    @Mock
    private UserRepository userRepository;

    @Mock
    private InvalidateTokenRepository invalidateTokenRepository;

    @Mock
    private OutboundIdentityClient outboundIdentityClient;

    @Mock
    private OutboundUserClient outboundUserClient;

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private AuthenticationService authenticationService;

    private User user;

    @BeforeEach
    void setUp() {
        user = User.builder()
                .id(USER_ID)
                .username(USERNAME)
                .password("encoded-password")
                .email("test@gmail.com")
                .roles(Set.of())
                .build();

        ReflectionTestUtils.setField(
                authenticationService,
                "SIGNER_KEY",
                SIGNER_KEY
        );

        ReflectionTestUtils.setField(
                authenticationService,
                "validateDuration",
                3600
        );

        ReflectionTestUtils.setField(
                authenticationService,
                "refreshableDuration",
                86400
        );

        ReflectionTestUtils.setField(
                authenticationService,
                "clientId",
                "test-client-id"
        );

        ReflectionTestUtils.setField(
                authenticationService,
                "clientSecret",
                "test-client-secret"
        );

        ReflectionTestUtils.setField(
                authenticationService,
                "redirectUrl",
                "http://localhost:5173/authenticate"
        );
    }

    // =====================================================
    // AUTHENTICATE
    // =====================================================

    @Test
    void authenticate_Success() {
        AuthenticationRequest request =
                new AuthenticationRequest(USERNAME, PASSWORD);

        when(userRepository.findByUsername(USERNAME))
                .thenReturn(Optional.of(user));

        when(passwordEncoder.matches(
                PASSWORD,
                "encoded-password"
        )).thenReturn(true);

        AuthenticationResponse result =
                authenticationService.authenticate(request);

        assertNotNull(result);
        assertTrue(result.isAuthenticated());
        assertNotNull(result.getToken());
        assertFalse(result.getToken().isBlank());

        verify(userRepository).findByUsername(USERNAME);
        verify(passwordEncoder).matches(
                PASSWORD,
                "encoded-password"
        );
    }

    @Test
    void authenticate_UserNotFound_ThrowsException() {
        AuthenticationRequest request =
                new AuthenticationRequest(USERNAME, PASSWORD);

        when(userRepository.findByUsername(USERNAME))
                .thenReturn(Optional.empty());

        AppException exception = assertThrows(
                AppException.class,
                () -> authenticationService.authenticate(request)
        );

        assertEquals(
                ErrorCode.USER_NOT_EXISTS,
                exception.getErrorCode()
        );

        verify(passwordEncoder, never()).matches(anyString(), anyString());
    }

    @Test
    void authenticate_WrongPassword_ThrowsException() {
        AuthenticationRequest request =
                new AuthenticationRequest(USERNAME, "wrong-password");

        when(userRepository.findByUsername(USERNAME))
                .thenReturn(Optional.of(user));

        when(passwordEncoder.matches(
                "wrong-password",
                "encoded-password"
        )).thenReturn(false);

        AppException exception = assertThrows(
                AppException.class,
                () -> authenticationService.authenticate(request)
        );

        assertEquals(
                ErrorCode.USER_NOT_EXISTS,
                exception.getErrorCode()
        );

        verify(passwordEncoder).matches(
                "wrong-password",
                "encoded-password"
        );
    }

    // =====================================================
    // INTROSPECT
    // =====================================================

    @Test
    void introspect_ValidToken_ReturnsTrue() throws Exception {
        String token = createToken(
                USER_ID,
                UUID.randomUUID().toString(),
                3600
        );

        when(invalidateTokenRepository.existsById(anyString()))
                .thenReturn(false);

        IntrospectResponse result =
                authenticationService.introspect(
                        IntrospectRequest.builder()
                                .token(token)
                                .build()
                );

        assertTrue(result.isValid());

        verify(invalidateTokenRepository).existsById(anyString());
    }

    @Test
    void introspect_ExpiredToken_ReturnsFalse() throws Exception {
        String token = createToken(
                USER_ID,
                UUID.randomUUID().toString(),
                -3600
        );

        IntrospectResponse result =
                authenticationService.introspect(
                        IntrospectRequest.builder()
                                .token(token)
                                .build()
                );

        assertFalse(result.isValid());

        verify(invalidateTokenRepository, never())
                .existsById(anyString());
    }

    @Test
    void introspect_InvalidToken_ReturnsFalse() {
        IntrospectResponse result =
                authenticationService.introspect(
                        IntrospectRequest.builder()
                                .token("invalid-token")
                                .build()
                );

        assertFalse(result.isValid());
    }

    @Test
    void introspect_RevokedToken_ReturnsFalse() throws Exception {
        String token = createToken(
                USER_ID,
                "revoked-token",
                3600
        );

        when(invalidateTokenRepository.existsById("revoked-token"))
                .thenReturn(true);

        IntrospectResponse result =
                authenticationService.introspect(
                        IntrospectRequest.builder()
                                .token(token)
                                .build()
                );

        assertFalse(result.isValid());

        verify(invalidateTokenRepository)
                .existsById("revoked-token");
    }

    @Test
    void introspect_NullToken_ReturnsFalse() {
        IntrospectResponse result =
                authenticationService.introspect(
                        IntrospectRequest.builder()
                                .token(null)
                                .build()
                );

        assertFalse(result.isValid());
    }

    // =====================================================
    // LOGOUT
    // =====================================================

    @Test
    void logout_ValidToken_SavesInvalidatedToken()
            throws Exception {

        String jti = "logout-token";

        String token = createToken(
                USER_ID,
                jti,
                3600
        );

        when(invalidateTokenRepository.existsById(jti))
                .thenReturn(false);

        LogoutRequest request = LogoutRequest.builder()
                .token(token)
                .build();

        authenticationService.logout(request);

        verify(invalidateTokenRepository).save(
                argThat(invalidated ->
                        jti.equals(invalidated.getId())
                                && invalidated.getExpiryTime() != null
                )
        );
    }

    @Test
    void logout_InvalidToken_DoesNotThrowException() {
        LogoutRequest request = LogoutRequest.builder()
                .token("invalid-token")
                .build();

        assertDoesNotThrow(
                () -> authenticationService.logout(request)
        );

        verify(invalidateTokenRepository, never())
                .save(any(InvalidateToken.class));
    }

    @Test
    void logout_ExpiredToken_DoesNotSaveInvalidatedToken()
            throws Exception {

        String token = createToken(
                USER_ID,
                "expired-logout",
                -3600
        );

        LogoutRequest request = LogoutRequest.builder()
                .token(token)
                .build();

        authenticationService.logout(request);

        verify(invalidateTokenRepository, never())
                .save(any(InvalidateToken.class));
    }

    // =====================================================
    // REFRESH TOKEN
    // =====================================================

    @Test
    void refreshToken_Success() throws Exception {
        String jti = "refresh-token";

        String token = createToken(
                USER_ID,
                jti,
                3600
        );

        when(invalidateTokenRepository.existsById(jti))
                .thenReturn(false);

        when(userRepository.findById(USER_ID))
                .thenReturn(Optional.of(user));

        RefreshTokenRequest request =
                RefreshTokenRequest.builder()
                        .token(token)
                        .build();

        AuthenticationResponse result =
                authenticationService.refreshToken(request);

        assertNotNull(result);
        assertTrue(result.isAuthenticated());
        assertNotNull(result.getToken());
        assertNotEquals(token, result.getToken());

        verify(invalidateTokenRepository).save(
                argThat(invalidated ->
                        jti.equals(invalidated.getId())
                )
        );

        verify(userRepository).findById(USER_ID);
    }

    @Test
    void refreshToken_InvalidToken_ThrowsException() {
        RefreshTokenRequest request =
                RefreshTokenRequest.builder()
                        .token("invalid-token")
                        .build();

        assertThrows(
                Exception.class,
                () -> authenticationService.refreshToken(request)
        );

        verify(userRepository, never()).findById(anyString());
        verify(invalidateTokenRepository, never())
                .save(any(InvalidateToken.class));
    }

    @Test
    void refreshToken_ExpiredToken_ThrowsException()
            throws Exception {

        String token = createToken(
                USER_ID,
                "expired-refresh",
                -3600
        );

        RefreshTokenRequest request =
                RefreshTokenRequest.builder()
                        .token(token)
                        .build();

        AppException exception = assertThrows(
                AppException.class,
                () -> authenticationService.refreshToken(request)
        );

        assertEquals(
                ErrorCode.UNAUTHENTICATED,
                exception.getErrorCode()
        );

        verify(userRepository, never()).findById(anyString());
    }

    @Test
    void refreshToken_UserNotFound_ThrowsException()
            throws Exception {

        String token = createToken(
                USER_ID,
                "refresh-no-user",
                3600
        );

        when(invalidateTokenRepository.existsById("refresh-no-user"))
                .thenReturn(false);

        when(userRepository.findById(USER_ID))
                .thenReturn(Optional.empty());

        RefreshTokenRequest request =
                RefreshTokenRequest.builder()
                        .token(token)
                        .build();

        AppException exception = assertThrows(
                AppException.class,
                () -> authenticationService.refreshToken(request)
        );

        assertEquals(
                ErrorCode.UNAUTHENTICATED,
                exception.getErrorCode()
        );

        verify(invalidateTokenRepository).save(
                any(InvalidateToken.class)
        );
    }

    @Test
    void refreshToken_RevokedToken_ThrowsException()
            throws Exception {

        String token = createToken(
                USER_ID,
                "already-revoked",
                3600
        );

        when(invalidateTokenRepository.existsById("already-revoked"))
                .thenReturn(true);

        RefreshTokenRequest request =
                RefreshTokenRequest.builder()
                        .token(token)
                        .build();

        AppException exception = assertThrows(
                AppException.class,
                () -> authenticationService.refreshToken(request)
        );

        assertEquals(
                ErrorCode.UNAUTHENTICATED,
                exception.getErrorCode()
        );

        verify(userRepository, never()).findById(anyString());
        verify(invalidateTokenRepository, never())
                .save(any(InvalidateToken.class));
    }

    // =====================================================
    // GOOGLE OUTBOUND IDENTITY
    // =====================================================

    @Test
    void outboundIdentity_ExistingUser_Success() {
        ExchangeTokenResponse exchangeResponse =
                ExchangeTokenResponse.builder()
                        .accessToken("google-access-token")
                        .build();

        OutboundUserResponse userInfo =
                OutboundUserResponse.builder()
                        .id("google-01")
                        .email("test@gmail.com")
                        .name("Test User")
                        .givenName("User")
                        .familyName("Test")
                        .build();

        when(outboundIdentityClient.exchangeToken(any()))
                .thenReturn(exchangeResponse);

        when(outboundUserClient.getUserInfo(
                "json",
                "google-access-token"
        )).thenReturn(userInfo);

        when(userRepository.findByEmail("test@gmail.com"))
                .thenReturn(Optional.of(user));

        AuthenticationResponse result =
                authenticationService.outboundIdentity("google-code");

        assertNotNull(result);
        assertTrue(result.isAuthenticated());
        assertNotNull(result.getToken());

        verify(userRepository).findByEmail("test@gmail.com");
        verify(userRepository, never()).save(any(User.class));
        verify(passwordEncoder, never()).encode(anyString());
    }

    @Test
    void outboundIdentity_NewUser_CreatesUserSuccessfully() {
        ExchangeTokenResponse exchangeResponse =
                ExchangeTokenResponse.builder()
                        .accessToken("google-access-token")
                        .build();

        OutboundUserResponse userInfo =
                OutboundUserResponse.builder()
                        .id("google-01")
                        .email("newuser@gmail.com")
                        .name("New User")
                        .givenName("User")
                        .familyName("New")
                        .build();

        Role userRole = Role.builder()
                .name(RoleDefine.USER.name())
                .build();

        User newUser = User.builder()
                .id("new-user-01")
                .username("New User")
                .email("newuser@gmail.com")
                .roles(Set.of(userRole))
                .build();

        when(outboundIdentityClient.exchangeToken(any()))
                .thenReturn(exchangeResponse);

        when(outboundUserClient.getUserInfo(
                "json",
                "google-access-token"
        )).thenReturn(userInfo);

        when(userRepository.findByEmail("newuser@gmail.com"))
                .thenReturn(Optional.empty());

        when(roleRepository.findById(RoleDefine.USER.name()))
                .thenReturn(Optional.of(userRole));

        when(passwordEncoder.encode(anyString()))
                .thenReturn("encoded-random-password");

        when(userRepository.save(any(User.class)))
                .thenReturn(newUser);

        AuthenticationResponse result =
                authenticationService.outboundIdentity("google-code");

        assertNotNull(result);
        assertTrue(result.isAuthenticated());
        assertNotNull(result.getToken());

        verify(roleRepository).findById(RoleDefine.USER.name());
        verify(passwordEncoder).encode(anyString());

        verify(userRepository).save(
                argThat(savedUser ->
                        "New User".equals(savedUser.getUsername())
                                && "newuser@gmail.com".equals(savedUser.getEmail())
                                && savedUser.getRoles().contains(userRole)
                )
        );
    }

    // =====================================================
    // JWT TEST HELPER
    // =====================================================

    private String createToken(
            String subject,
            String jti,
            long expirationSeconds
    ) throws Exception {

        Date issueTime = new Date();

        Date expirationTime = new Date(
                issueTime.getTime() + expirationSeconds * 1000
        );

        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(subject)
                .issuer("huumod.com")
                .issueTime(issueTime)
                .expirationTime(expirationTime)
                .jwtID(jti)
                .claim("scope", "ROLE_USER")
                .build();

        JWSObject jwsObject = new JWSObject(
                new JWSHeader(JWSAlgorithm.HS256),
                new Payload(claims.toJSONObject())
        );

        jwsObject.sign(new MACSigner(SIGNER_KEY.getBytes()));

        return jwsObject.serialize();
    }
}
