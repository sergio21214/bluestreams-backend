package com.spmf;

import com.spmf.auth.LoginThrottleService;
import com.spmf.auth.RefreshToken;
import com.spmf.auth.RefreshTokenRepository;
import com.spmf.auth.RefreshTokenService;
import com.spmf.dto.LoginRequest;
import com.spmf.dto.RegisterRequest;

import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.Cookie;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import org.mindrot.jbcrypt.BCrypt;
import jakarta.ws.rs.core.NewCookie;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

@Path("/auth")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class AuthResource {

    @Inject
    RefreshTokenService refreshTokenService;

    @Inject
    RefreshTokenRepository refreshTokenRepository;

    @Inject
    LoginThrottleService loginThrottleService;

    @POST
    @Path("/register")
    @Transactional
    public Response register(
            @Valid RegisterRequest request
    ) {

        User existingUser =
                User.find(
                        "username",
                        request.username
                ).firstResult();

        if (existingUser != null) {

            return Response.status(
                    Response.Status.CONFLICT
            ).entity(
                    "Username already exists"
            ).build();
        }

        User existingEmail =
                User.find(
                        "email",
                        request.email
                ).firstResult();

        if (existingEmail != null) {

            return Response.status(
                    Response.Status.CONFLICT
            ).entity(
                    "Email already exists"
            ).build();
        }

        User user = new User();

        user.username =
                request.username;

        user.email =
                request.email;

        user.passwordHash =
                BCrypt.hashpw(
                        request.password,
                        BCrypt.gensalt()
                );

        user.role = "USER";

        user.enabled = true;

        user.persist();

        return Response.ok(
                "User created"
        ).build();
    }

    @POST
    @Path("/login")
    public Response login(
            @Valid LoginRequest request
    ) {

        String username = request.username;
        String throttleKey = username;

        if (loginThrottleService.isBlocked(throttleKey)) {
            return Response.status(429)
                    .header(
                            "Retry-After",
                            loginThrottleService.retryAfterSeconds(throttleKey)
                    )
                    .entity("Too many login attempts. Try again later.")
                    .build();
        }

        User user =
                User.find(
                        "username",
                        username
                ).firstResult();

        if (user == null) {
            loginThrottleService.recordFailure(throttleKey);

            return Response.status(
                    Response.Status.UNAUTHORIZED
            ).build();
        }

        boolean valid =
                BCrypt.checkpw(
                        request.password,
                        user.passwordHash
                );

        if (!valid) {
            loginThrottleService.recordFailure(throttleKey);

            return Response.status(
                    Response.Status.UNAUTHORIZED
            ).build();
        }

        if (Boolean.FALSE.equals(user.enabled)) {
            loginThrottleService.recordFailure(throttleKey);

            return Response.status(
                    Response.Status.FORBIDDEN
            ).build();
        }

        loginThrottleService.recordSuccess(throttleKey);

        // Sign first: if the JWT signing key is unavailable, do not revoke
        // existing refresh tokens or create an unusable new token row.
        String token =
                JwtUtil.generateToken(
                        user.id,
                        user.username,
                        user.role
                );

        RefreshToken refreshToken =
                refreshTokenService.create(user.id);

        return Response.ok(
                        Map.of(
                                "token", token
                        )
                )
                .cookie(refreshCookie(refreshToken))
                .build();
    }

    @GET
    @Path("/check")
    @Authenticated
    public Response check() {
        return Response.ok().build();
    }

    @POST
    @Path("/refresh")
    @Transactional
    public Response refresh(
            @CookieParam("refreshToken")
            Cookie refreshCookie
    ) {

        if (refreshCookie == null) {
            return Response.status(401).build();
        }

        Optional<RefreshToken> optional =
                refreshTokenRepository.findByToken(
                        refreshCookie.getValue()
                );

        if (optional.isEmpty()) {

            return Response
                    .status(401)
                    .build();

        }

        RefreshToken refresh =
                optional.get();

        if (refresh.revoked) {

            return Response.status(401).build();

        }

        if (
                refresh.expiresAt.isBefore(
                        LocalDateTime.now()
                )
        ) {

            return Response.status(401).build();

        }

        User user =
                User.findById(
                        refresh.userId
                );

        if (user == null) {

            return Response.status(401).build();

        }

        if (Boolean.FALSE.equals(user.enabled)) {

            return Response.status(401).build();

        }

        String jwt =
                JwtUtil.generateToken(

                        user.id,

                        user.username,

                        user.role

                );

        RefreshToken rotated =
                refreshTokenService.create(user.id);

        return Response.ok(

                Map.of(
                        "token",
                        jwt
                )

        )
                .cookie(refreshCookie(rotated))
                .build();
    }

    private NewCookie refreshCookie(RefreshToken refreshToken) {
        return new NewCookie.Builder("refreshToken")
                .value(refreshToken.token)
                .path("/")
                .httpOnly(true)
                .secure(true)
                .sameSite(NewCookie.SameSite.NONE)
                .maxAge(60 * 60 * 24 * 30)
                .build();
    }

}