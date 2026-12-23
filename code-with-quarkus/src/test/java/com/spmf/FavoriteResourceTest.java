package com.spmf;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;

@QuarkusTest
class FavoriteResourceTest {

    private long mediaId;

    @BeforeEach
    void setUp() {
        AtomicLong createdId = new AtomicLong();

        QuarkusTransaction.requiringNew().run(() -> {
            UserFavorite.deleteAll();
            MediaItem.deleteAll();

            MediaItem media = new MediaItem();
            media.title = "Favorite Movie";
            media.poster = "https://img.test/favorite.jpg";
            media.mediaType = "movie";
            media.genre = "Action";
            media.persist();
            createdId.set(media.id);
        });

        mediaId = createdId.get();
    }

    @Test
    void requiresProfileHeader() {
        given()
                .when()
                .get("/favorites")
                .then()
                .statusCode(400);

        given()
                .when()
                .post("/favorites/{mediaId}", mediaId)
                .then()
                .statusCode(400);

        given()
                .when()
                .delete("/favorites/{mediaId}", mediaId)
                .then()
                .statusCode(400);
    }

    @Test
    void addsListsAndRemovesFavoritesIdempotently() {
        given()
                .header("X-Profile-Id", 1)
                .when()
                .post("/favorites/{mediaId}", mediaId)
                .then()
                .statusCode(200)
                .body("id", is((int) mediaId))
                .body("title", is("Favorite Movie"))
                .body("poster", is("https://img.test/favorite.jpg"))
                .body("mediaType", is("movie"))
                .body("genre", is("Action"));

        given()
                .header("X-Profile-Id", 1)
                .when()
                .post("/favorites/{mediaId}", mediaId)
                .then()
                .statusCode(200);

        given()
                .header("X-Profile-Id", 1)
                .when()
                .get("/favorites")
                .then()
                .statusCode(200)
                .body("size()", is(1))
                .body("[0].id", is((int) mediaId));

        given()
                .header("X-Profile-Id", 2)
                .when()
                .get("/favorites")
                .then()
                .statusCode(200)
                .body("size()", is(0));

        given()
                .header("X-Profile-Id", 1)
                .when()
                .delete("/favorites/{mediaId}", mediaId)
                .then()
                .statusCode(204);

        given()
                .header("X-Profile-Id", 1)
                .when()
                .delete("/favorites/{mediaId}", mediaId)
                .then()
                .statusCode(204);

        given()
                .header("X-Profile-Id", 1)
                .when()
                .get("/favorites")
                .then()
                .statusCode(200)
                .body("size()", is(0));
    }

    @Test
    void rejectsUnknownMedia() {
        given()
                .header("X-Profile-Id", 1)
                .when()
                .post("/favorites/{mediaId}", 999999L)
                .then()
                .statusCode(404);
    }

    @Test
    void skipsFavoritesWhoseMediaWasDeleted() {
        given()
                .header("X-Profile-Id", 1)
                .when()
                .post("/favorites/{mediaId}", mediaId)
                .then()
                .statusCode(200);

        QuarkusTransaction.requiringNew().run(() -> MediaItem.deleteById(mediaId));

        given()
                .header("X-Profile-Id", 1)
                .when()
                .get("/favorites")
                .then()
                .statusCode(200)
                .body("size()", is(0));
    }
}
