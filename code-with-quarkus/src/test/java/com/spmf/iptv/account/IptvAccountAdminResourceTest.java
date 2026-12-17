package com.spmf.iptv.account;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;

@QuarkusTest
@TestSecurity(user = "admin", roles = "ADMIN")
class IptvAccountAdminResourceTest {

    private static final String PLAYLIST = """
            http://provider1.example.com:80/get.php?username=user1&password=pass1&type=m3u_plus # 2027-08-19
            https://provider2.example.com/live/list.m3u8
            """;

    @BeforeEach
    void cleanDatabase() {
        QuarkusTransaction.requiringNew().run(() -> IptvAccount.deleteAll());
    }

    @Test
    void importsTextPlaylistAndReportsListAndStats() {
        given()
                .contentType("text/plain")
                .body(PLAYLIST)
                .when()
                .post("/admin/iptv/accounts/import")
                .then()
                .statusCode(200)
                .body("total", is(2))
                .body("inserted", is(2))
                .body("updated", is(0));

        given()
                .when()
                .get("/admin/iptv/accounts")
                .then()
                .statusCode(200)
                .body("size()", is(2))
                .body("[0].status", is("UNKNOWN"))
                .body("[0].type", is("XTREAM"))
                .body("[1].type", is("M3U8"));

        given()
                .when()
                .get("/admin/iptv/accounts?status=UNKNOWN")
                .then()
                .statusCode(200)
                .body("size()", is(2));

        given()
                .when()
                .get("/admin/iptv/accounts/stats")
                .then()
                .statusCode(200)
                .body("total", is(2))
                .body("unknown", is(2))
                .body("active", is(0))
                .body("dead", is(0))
                .body("expired", is(0));
    }

    @Test
    void importsJsonPlaylistAndUpdatesExistingAccounts() {
        given()
                .contentType("application/json")
                .body(Map.of("content", PLAYLIST))
                .when()
                .post("/admin/iptv/accounts/import")
                .then()
                .statusCode(200)
                .body("total", is(2))
                .body("inserted", is(2))
                .body("updated", is(0));

        given()
                .contentType("application/json")
                .body(Map.of("content", PLAYLIST))
                .when()
                .post("/admin/iptv/accounts/import")
                .then()
                .statusCode(200)
                .body("total", is(2))
                .body("inserted", is(0))
                .body("updated", is(2));

        given()
                .when()
                .get("/admin/iptv/accounts")
                .then()
                .statusCode(200)
                .body("size()", is(2));
    }

    @Test
    void rejectsInvalidImportsAndStatusFilters() {
        given()
                .contentType("text/plain")
                .body("   ")
                .when()
                .post("/admin/iptv/accounts/import")
                .then()
                .statusCode(400);

        given()
                .contentType("application/json")
                .body(Map.of())
                .when()
                .post("/admin/iptv/accounts/import")
                .then()
                .statusCode(400);

        given()
                .when()
                .get("/admin/iptv/accounts?status=NOT_A_STATUS")
                .then()
                .statusCode(400);
    }

    @Test
    void setsDefaultAccountAndHandlesMissingAccounts() {
        given()
                .contentType("text/plain")
                .body(PLAYLIST)
                .when()
                .post("/admin/iptv/accounts/import")
                .then()
                .statusCode(200);

        List<Map<String, Object>> accounts = given()
                .when()
                .get("/admin/iptv/accounts")
                .then()
                .statusCode(200)
                .extract()
                .jsonPath()
                .getList("$");

        Long firstId = ((Number) accounts.get(0).get("id")).longValue();
        Long secondId = ((Number) accounts.get(1).get("id")).longValue();

        given()
                .when()
                .put("/admin/iptv/accounts/{id}/default", firstId)
                .then()
                .statusCode(200)
                .body("isDefault", is(true));

        given()
                .when()
                .put("/admin/iptv/accounts/{id}/default", secondId)
                .then()
                .statusCode(200)
                .body("isDefault", is(true));

        List<Map<String, Object>> updated = given()
                .when()
                .get("/admin/iptv/accounts")
                .then()
                .statusCode(200)
                .extract()
                .jsonPath()
                .getList("$");

        Map<String, Object> first = updated.stream()
                .filter(row -> ((Number) row.get("id")).longValue() == firstId)
                .findFirst()
                .orElseThrow();

        Map<String, Object> second = updated.stream()
                .filter(row -> ((Number) row.get("id")).longValue() == secondId)
                .findFirst()
                .orElseThrow();

        org.junit.jupiter.api.Assertions.assertFalse((Boolean) first.get("isDefault"));
        org.junit.jupiter.api.Assertions.assertTrue((Boolean) second.get("isDefault"));

        given()
                .when()
                .put("/admin/iptv/accounts/{id}/default", 999999L)
                .then()
                .statusCode(404);

        given()
                .when()
                .post("/admin/iptv/accounts/{id}/check", 999999L)
                .then()
                .statusCode(404);
    }
}
