package com.spmf.observability;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
@TestProfile(TraceAutoInstrumentationTest.OtelEnabledProfile.class)
class TraceAutoInstrumentationTest {

    public static class OtelEnabledProfile implements QuarkusTestProfile {

        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of(
                    "quarkus.otel.sdk.disabled", "false",
                    "quarkus.otel.traces.enabled", "true",
                    "quarkus.otel.exporter.otlp.enabled", "false",
                    "quarkus.otel.bsp.schedule.delay", "100ms"
            );
        }
    }

    @BeforeEach
    void cleanDatabase() {
        QuarkusTransaction.requiringNew().run(() -> TraceSpan.deleteAll());
    }

    @Test
    void recordsAutoInstrumentedHttpSpans() throws Exception {
        given()
                .when()
                .get("/admin/system/traces")
                .then()
                .statusCode(401);

        AtomicLong count = new AtomicLong();

        for (int attempt = 0; attempt < 100; attempt++) {
            QuarkusTransaction.requiringNew().run(
                    () -> count.set(TraceSpan.count())
            );

            if (count.get() > 0) {
                break;
            }

            Thread.sleep(100L);
        }

        assertTrue(
                count.get() > 0,
                "Expected OpenTelemetry HTTP spans to be archived"
        );
    }
}
