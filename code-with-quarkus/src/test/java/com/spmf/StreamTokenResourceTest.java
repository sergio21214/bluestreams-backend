package com.spmf;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.restassured.path.json.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicLong;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
@TestSecurity(user = "user", roles = "USER")
class StreamTokenResourceTest {

    private long mediaId;
    private Path file;

    @BeforeEach
    void setUp() throws Exception {
        file = Files.createTempFile("stream-token-test", ".mp3");
        Files.writeString(file, "audio-bytes");

        AtomicLong createdId = new AtomicLong();

        QuarkusTransaction.requiringNew().run(() -> {
            MediaItem item = new MediaItem();
            item.title = "Stream Test";
            item.mediaType = "music";
            item.filePath = file.toString();
            item.persist();
            createdId.set(item.id);
        });

        mediaId = createdId.get();
    }

    @AfterEach
    void tearDown() throws Exception {
        QuarkusTransaction.requiringNew().run(
                () -> MediaItem.deleteById(mediaId)
        );
        Files.deleteIfExists(file);
    }

    @Test
    void issuesTokenAndKeepsLegacyStreamWorking() {
        JsonPath token = given()
                .when()
                .get("/music/stream-token/{id}", mediaId)
                .then()
                .statusCode(200)
                .body("expiresIn", greaterThan(0))
                .body("expiresAt", notNullValue())
                .extract()
                .jsonPath();

        String path = token.getString("path");
        String url = token.getString("url");

        assertTrue(path.startsWith("/music/stream/" + mediaId + "?"));
        assertEquals(path, url);

        given()
                .when()
                .get(path)
                .then()
                .statusCode(200)
                .body(is("audio-bytes"))
                .header("Accept-Ranges", "bytes");

        given()
                .when()
                .get("/music/stream/{id}", mediaId)
                .then()
                .statusCode(200)
                .body(is("audio-bytes"));

        given()
                .queryParam("expires", 9999999999L)
                .queryParam("signature", "invalid")
                .when()
                .get("/music/stream/{id}", mediaId)
                .then()
                .statusCode(403);

        given()
                .when()
                .get("/music/stream-token/{id}", 999999L)
                .then()
                .statusCode(404);
    }
}
