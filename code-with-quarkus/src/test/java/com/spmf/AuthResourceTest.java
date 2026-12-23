package com.spmf;

import com.spmf.auth.LoginThrottleService;
import com.spmf.auth.RefreshTokenRepository;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@QuarkusTest
class AuthResourceTest {

    @Inject
    RefreshTokenRepository refreshTokenRepository;

    @Inject
    LoginThrottleService loginThrottleService;

    @BeforeEach
    void cleanDatabase() {
        loginThrottleService.clear();

        QuarkusTransaction.requiringNew().run(() -> {
            refreshTokenRepository.deleteAll();
            User.deleteAll();
        });
    }

    @Test
    void registersUsersAndRejectsDuplicateIdentityFields() {
        Map<String, String> request = Map.of(
                "username", "alice",
                "email", "alice@example.com",
                "password", "secret"
        );

        given()
                .contentType("application/json")
                .body(request)
                .when()
                .post("/auth/register")
                .then()
                .statusCode(200)
                .body(is("User created"));

        given()
                .contentType("application/json")
                .body(Map.of(
                        "username", "alice",
                        "email", "other@example.com",
                        "password", "secret"
                ))
                .when()
                .post("/auth/register")
                .then()
                .statusCode(409)
                .body(is("Username already exists"));

        given()
                .contentType("application/json")
                .body(Map.of(
                        "username", "other",
                        "email", "alice@example.com",
                        "password", "secret"
                ))
                .when()
                .post("/auth/register")
                .then()
                .statusCode(409)
                .body(is("Email already exists"));
    }

    @Test
    void rejectsInvalidLoginAttempts() {
        given()
                .contentType("application/json")
                .body(Map.of(
                        "username", "missing",
                        "password", "secret"
                ))
                .when()
                .post("/auth/login")
                .then()
                .statusCode(401);

        given()
                .contentType("application/json")
                .body(Map.of(
                        "username", "alice",
                        "email", "alice@example.com",
                        "password", "secret"
                ))
                .when()
                .post("/auth/register")
                .then()
                .statusCode(200);

        given()
                .contentType("application/json")
                .body(Map.of(
                        "username", "alice",
                        "password", "wrong"
                ))
                .when()
                .post("/auth/login")
                .then()
                .statusCode(401);
    }

    @Test
    void rejectsMissingOrUnknownRefreshTokens() {
        given()
                .contentType("application/json")
                .when()
                .post("/auth/refresh")
                .then()
                .statusCode(401);

        given()
                .contentType("application/json")
                .cookie("refreshToken", "unknown-token")
                .when()
                .post("/auth/refresh")
                .then()
                .statusCode(401);
    }

    @Test
    void throttlesRepeatedFailedLogins() {
        for (int attempt = 0; attempt < LoginThrottleService.MAX_ATTEMPTS; attempt++) {
            given()
                    .contentType("application/json")
                    .body(Map.of(
                            "username", "throttled",
                            "password", "wrong"
                    ))
                    .when()
                    .post("/auth/login")
                    .then()
                    .statusCode(401);
        }

        given()
                .contentType("application/json")
                .body(Map.of(
                        "username", "throttled",
                        "password", "wrong"
                ))
                .when()
                .post("/auth/login")
                .then()
                .statusCode(429)
                .header("Retry-After", notNullValue());
    }

    @Test
    void logsInAndRotatesRefreshToken() {
        given()
                .contentType("application/json")
                .body(Map.of(
                        "username", "alice",
                        "email", "alice@example.com",
                        "password", "secret"
                ))
                .when()
                .post("/auth/register")
                .then()
                .statusCode(200);

        String refreshCookie = given()
                .contentType("application/json")
                .body(Map.of(
                        "username", "alice",
                        "password", "secret"
                ))
                .when()
                .post("/auth/login")
                .then()
                .statusCode(200)
                .body("token", notNullValue())
                .extract()
                .cookie("refreshToken");

        assertNotNull(refreshCookie);

        String rotatedCookie = given()
                .contentType("application/json")
                .cookie("refreshToken", refreshCookie)
                .when()
                .post("/auth/refresh")
                .then()
                .statusCode(200)
                .body("token", notNullValue())
                .extract()
                .cookie("refreshToken");

        assertNotNull(rotatedCookie);
        assertNotEquals(refreshCookie, rotatedCookie);

        given()
                .contentType("application/json")
                .cookie("refreshToken", refreshCookie)
                .when()
                .post("/auth/refresh")
                .then()
                .statusCode(401);

        given()
                .contentType("application/json")
                .cookie("refreshToken", rotatedCookie)
                .when()
                .post("/auth/refresh")
                .then()
                .statusCode(200);
    }

    @Test
    void rejectsInvalidPayloads() {
        given()
                .contentType("application/json")
                .body(Map.of(
                        "username", "",
                        "email", "not-an-email",
                        "password", ""
                ))
                .when()
                .post("/auth/register")
                .then()
                .statusCode(400);

        given()
                .contentType("application/json")
                .body(Map.of(
                        "username", "",
                        "password", ""
                ))
                .when()
                .post("/auth/login")
                .then()
                .statusCode(400);
    }

    @Test
    void rejectsDisabledUserLogin() {
        given()
                .contentType("application/json")
                .body(Map.of(
                        "username", "disabled",
                        "email", "disabled@example.com",
                        "password", "secret"
                ))
                .when()
                .post("/auth/register")
                .then()
                .statusCode(200);

        QuarkusTransaction.requiringNew().run(
                () -> User.update(
                        "enabled = false where username = ?1",
                        "disabled"
                )
        );

        given()
                .contentType("application/json")
                .body(Map.of(
                        "username", "disabled",
                        "password", "secret"
                ))
                .when()
                .post("/auth/login")
                .then()
                .statusCode(403);
    }
}
