package com.spmf;

import com.spmf.auth.RefreshTokenRepository;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;

@QuarkusTest
class AuthResourceTest {

    @Inject
    RefreshTokenRepository refreshTokenRepository;

    @BeforeEach
    void cleanDatabase() {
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
}
