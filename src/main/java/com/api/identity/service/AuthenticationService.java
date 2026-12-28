package com.api.identity.service;

import com.api.identity.constant.RoleDefine;
import com.api.identity.dto.request.*;
import com.api.identity.dto.response.AuthenticationResponse;
import com.api.identity.dto.response.IntrospectResponse;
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
import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.text.ParseException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
@FieldDefaults(level = AccessLevel.PRIVATE)
public class AuthenticationService {

    final UserRepository userRepository;
    final InvalidateTokenRepository invalidateTokenRepository;
    final OutboundIdentityClient outboundIdentityClient;
    final OutboundUserClient outboundUserClient;
    final RoleRepository roleRepository;
    final PasswordEncoder passwordEncoder;

    @Value("${jwt.signerKey}")
    String SIGNER_KEY;

    @Value("${jwt.valid-duration}")
    int validateDuration;

    @Value("${jwt.refreshable-duration}")
    int refreshableDuration;

    @Value("${app.config.client-id}")
    String clientId;

    @Value("${app.config.client-secret}")
    String clientSecret;

    @Value("${app.config.redirect-url}")
    String redirectUrl;

    @NonFinal
    static final String GRANT_TYPE = "authorization_code";

    public IntrospectResponse introspect(IntrospectRequest request) {
        String token = request.getToken();

        boolean valid = true;

        try {
            verifyToken(token, true);
        }catch (AppException | JOSEException | ParseException e) {
            valid = false;
        }

        return IntrospectResponse.builder()
                .valid(valid)
                .build();
    }

    public AuthenticationResponse authenticate(AuthenticationRequest request) {
        var user = userRepository.findByUsername(request.getUsername()).orElseThrow(
                () -> new AppException(ErrorCode.USER_NOT_EXISTS)
        );

        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(20);

        boolean authenticated = passwordEncoder.matches(request.getPassword(), user.getPassword());

        if (!authenticated) {
            throw new AppException(ErrorCode.USER_NOT_EXISTS);
        }

        var token = generateToken(user);

        return AuthenticationResponse.builder()
                .token(token)
                .authenticated(true)
                .build();
    }

    public AuthenticationResponse outboundIdentity(String code) {

        var response = outboundIdentityClient.exchangeToken(ExchangeTokenRequest.builder()
                        .code(code)
                        .clientId(clientId)
                        .clientSecret(clientSecret)
                        .redirectUri(redirectUrl)
                        .grantType(GRANT_TYPE)
                .build());

        var userInfo = outboundUserClient.getUserInfo("json", response.getAccessToken());
        var user = userRepository.findByEmail(userInfo.getEmail()).orElse(null);

        if (Objects.isNull(user)) {
            Set<Role> roles = new HashSet<>();
            roleRepository.findById(RoleDefine.USER.name()).ifPresent(roles::add);
            user = userRepository.save(User.builder()
                            .id(userInfo.getId())
                            .username(userInfo.getName())
                            .password(passwordEncoder.encode(userInfo.getEmail()))
                            .firstName(userInfo.getFamilyName())
                            .lastName(userInfo.getGivenName())
                            .email(userInfo.getEmail())
                            .roles(roles)
                    .build());
        }

        String token = generateToken(user);

        return AuthenticationResponse.builder()
                .token(token)
                .authenticated(true)
                .build();
    }

    private SignedJWT verifyToken(String token, boolean isValid)
            throws JOSEException, ParseException {

        JWSVerifier verifier = new MACVerifier(SIGNER_KEY.getBytes());

        SignedJWT signedJWT = SignedJWT.parse(token);

        Date expiryTime = (isValid)
                ? new Date(signedJWT.getJWTClaimsSet().getIssueTime().toInstant()
                .plus(refreshableDuration, ChronoUnit.SECONDS).toEpochMilli())
                : signedJWT.getJWTClaimsSet().getExpirationTime();

        var verified = signedJWT.verify(verifier);

        if (!verified || expiryTime == null || !expiryTime.after(new Date())) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }

        return signedJWT;
    }

    public void logout(LogoutRequest request) {
        try {
            var sigToken = verifyToken(request.getToken(), true);

            String jti = sigToken.getJWTClaimsSet().getJWTID();

            if (invalidateTokenRepository.existsById(jti)) {
                throw new AppException(ErrorCode.UNAUTHORIZED);
            }

            Date expiryTime = sigToken.getJWTClaimsSet().getExpirationTime();

            InvalidateToken invalidateToken = InvalidateToken.builder()
                    .Id(jti)
                    .expiryTime(expiryTime)
                    .build();
            invalidateTokenRepository.save(invalidateToken);
        } catch (ParseException | JOSEException e) {
            throw new RuntimeException("Logout failed", e);
        }
    }

    public AuthenticationResponse refreshToken(RefreshTokenRequest request) throws ParseException, JOSEException {
        var sigJWT = verifyToken(request.getToken(), true);

        var jti = sigJWT.getJWTClaimsSet().getJWTID();
        var expiryTime = sigJWT.getJWTClaimsSet().getExpirationTime();

        InvalidateToken validate = InvalidateToken.builder()
                .Id(jti)
                .expiryTime(expiryTime)
                .build();
        invalidateTokenRepository.save(validate);

        var username = sigJWT.getJWTClaimsSet().getSubject();

        var user = userRepository.findById(username).orElseThrow(
                () -> new AppException(ErrorCode.UNAUTHENTICATED)
        );

        var generatedToken = generateToken(user);

        return AuthenticationResponse.builder()
                .token(generatedToken)
                .authenticated(true)
                .build();
    }

    private String generateToken(User user) {

        JWSHeader jwsHeader = new JWSHeader(JWSAlgorithm.HS256);

        JWTClaimsSet jwtClaimsSet = new JWTClaimsSet.Builder()
                .subject(user.getId())
                .issuer("huumod.com")
                .issueTime(new Date())
                .expirationTime(new Date(
                        Instant.now().plus(validateDuration, ChronoUnit.SECONDS).toEpochMilli()
                ))
                .jwtID(UUID.randomUUID().toString())
                .claim("scope", buildScope(user))
                .build();

        Payload payload = new Payload(jwtClaimsSet.toJSONObject());

        JWSObject jwsObject = new JWSObject(jwsHeader, payload);

        try {
            jwsObject.sign(new MACSigner(SIGNER_KEY.getBytes()));
            return jwsObject.serialize();
        }catch (Exception e) {
            log.info("can't create token: {}", e.getMessage());
            throw new RuntimeException(e);
        }
    }

    private String buildScope(User user) {
        StringJoiner stringJoiner = new StringJoiner(" ");
        if (!CollectionUtils.isEmpty(user.getRoles())) {
            user.getRoles().forEach(role -> {
                stringJoiner.add("ROLE_" + role.getName());
                if (!CollectionUtils.isEmpty(role.getPermissions())) {
                    role.getPermissions().forEach(permission ->
                        stringJoiner.add(permission.getName()));
                }
            });
        }
        return stringJoiner.toString();
    }
}
