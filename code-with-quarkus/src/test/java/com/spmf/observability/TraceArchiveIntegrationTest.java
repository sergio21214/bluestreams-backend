package com.spmf.observability;

import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.api.trace.Tracer;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.opentelemetry.context.Scope;
import io.opentelemetry.sdk.common.CompletableResultCode;
import io.opentelemetry.sdk.resources.Resource;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor;
import io.opentelemetry.sdk.trace.export.SpanExporter;
import io.opentelemetry.sdk.trace.samplers.Sampler;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import jakarta.inject.Inject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
@TestSecurity(user = "admin", roles = "ADMIN")
class TraceArchiveIntegrationTest {

    @Inject
    TraceArchiveExporter exporter;

    @Inject
    TraceArchiveService service;

    @BeforeEach
    void cleanDatabase() {
        QuarkusTransaction.requiringNew().run(() -> TraceSpan.deleteAll());
    }

    @Test
    void archivesSpansAndExposesAdminTraceApi() {
        List<SpanData> captured = new ArrayList<>();
        SpanExporter collectingExporter = new SpanExporter() {
            @Override
            public CompletableResultCode export(Collection<SpanData> spans) {
                captured.addAll(spans);
                return CompletableResultCode.ofSuccess();
            }

            @Override
            public CompletableResultCode flush() {
                return CompletableResultCode.ofSuccess();
            }

            @Override
            public CompletableResultCode shutdown() {
                return CompletableResultCode.ofSuccess();
            }
        };
        SdkTracerProvider provider = SdkTracerProvider.builder()
                .setResource(
                        Resource.create(
                                Attributes.of(
                                        AttributeKey.stringKey("service.name"),
                                        "bluestreams-test"
                                )
                        )
                )
                .setSampler(Sampler.alwaysOn())
                .addSpanProcessor(SimpleSpanProcessor.create(collectingExporter))
                .build();

        String rootSpanId = "";

        try (provider) {
            Tracer tracer = provider.get("bluestreams-test");

            Span root = tracer.spanBuilder("GET /music/home")
                    .setSpanKind(SpanKind.SERVER)
                    .setAttribute("http.method", "GET")
                    .setAttribute("http.status_code", 200L)
                    .setAttribute("sampled", true)
                    .setAttribute("authorization", "Bearer secret")
                    .setAttribute(
                            AttributeKey.stringArrayKey("tags"),
                            List.of("music", "home")
                    )
                    .startSpan();

            rootSpanId = root.getSpanContext().getSpanId();

            try (Scope rootScope = root.makeCurrent()) {
                Span child = tracer.spanBuilder("music.library")
                        .setSpanKind(SpanKind.INTERNAL)
                        .setAttribute("password", "hunter2")
                        .startSpan();

                try (Scope childScope = child.makeCurrent()) {
                    child.addEvent("cache.miss");

                    for (int index = 0; index < 25; index++) {
                        child.addEvent("extra-" + index);
                    }

                    child.setStatus(StatusCode.ERROR, "boom");
                } finally {
                    child.end();
                }
            } finally {
                root.end();
            }
        }

        List<SpanData> spans = captured;

        assertTrue(
                exporter.export(spans)
                        .join(5, TimeUnit.SECONDS)
                        .isSuccess()
        );
        assertTrue(exporter.export(List.of()).join(5, TimeUnit.SECONDS).isSuccess());
        assertTrue(exporter.flush().join(5, TimeUnit.SECONDS).isSuccess());
        assertTrue(exporter.shutdown().join(5, TimeUnit.SECONDS).isSuccess());
        service.record(List.of());

        String traceId = spans.get(0).getTraceId();

        given()
                .when()
                .get("/admin/system/traces")
                .then()
                .statusCode(200)
                .body("size()", is(1))
                .body("[0].traceId", is(traceId))
                .body("[0].rootName", is("GET /music/home"))
                .body("[0].service", is("bluestreams-test"))
                .body("[0].spanCount", is(2))
                .body("[0].errorCount", is(1))
                .body("[0].status", is("ERROR"));

        given()
                .queryParam("service", "bluestreams-test")
                .when()
                .get("/admin/system/traces")
                .then()
                .statusCode(200)
                .body("size()", is(1));

        given()
                .queryParam("name", "music")
                .when()
                .get("/admin/system/traces")
                .then()
                .statusCode(200)
                .body("size()", is(1));

        given()
                .queryParam("service", "other-service")
                .when()
                .get("/admin/system/traces")
                .then()
                .statusCode(200)
                .body("size()", is(0));

        given()
                .queryParam("minDurationMs", "999999")
                .when()
                .get("/admin/system/traces")
                .then()
                .statusCode(200)
                .body("size()", is(0));

        given()
                .when()
                .get("/admin/system/traces/{traceId}", traceId)
                .then()
                .statusCode(200)
                .body("traceId", is(traceId))
                .body("rootName", is("GET /music/home"))
                .body("spanCount", is(2))
                .body("errorCount", is(1))
                .body("status", is("ERROR"))
                .body("spans.size()", is(2))
                .body("spans[0].name", is("GET /music/home"))
                .body("spans[0].attributes.authorization", is("[redacted]"))
                .body("spans[0].attributes.tags[0]", is("music"))
                .body("spans[0].attributes['http.method']", is("GET"))
                .body("spans[1].name", is("music.library"))
                .body("spans[1].parentSpanId", is(rootSpanId))
                .body("spans[1].attributes.password", is("[redacted]"))
                .body("spans[1].events[0].name", is("cache.miss"));

        given()
                .when()
                .get("/admin/system/traces/{traceId}", "missing-trace")
                .then()
                .statusCode(404);
    }

    @Test
    void readsSpansWithMalformedAttributes() {
        TraceSpan span = new TraceSpan();
        span.traceId = "trace-malformed";
        span.spanId = "span-malformed";
        span.serviceName = "test";
        span.name = "test.span";
        span.startEpochNanos = TraceArchiveService.epochNanos(java.time.Instant.now());
        span.endEpochNanos = span.startEpochNanos + 1_000_000L;
        span.durationMicros = 1000L;
        span.statusCode = "OK";
        span.attributes = "{broken";
        span.events = "also-broken";

        QuarkusTransaction.requiringNew().run(() -> span.persist());

        given()
                .when()
                .get("/admin/system/traces/{traceId}", span.traceId)
                .then()
                .statusCode(200)
                .body("rootName", is("test.span"))
                .body("spans[0].attributes.size()", is(0))
                .body("spans[0].events.size()", is(0));
    }

    @Test
    void handlesArchiveEdgeCases() {
        long base = TraceArchiveService.epochNanos(java.time.Instant.now());

        TraceSpan blank = new TraceSpan();
        blank.traceId = " ";
        TraceSpan noTrace = new TraceSpan();
        TraceSpan noRootFirst = buildSpan(
                "trace-no-root",
                "span-a",
                "missing-parent",
                "first.span",
                base + 100L,
                base + 900L,
                null,
                null
        );
        TraceSpan noRootSecond = buildSpan(
                "trace-no-root",
                "span-b",
                "missing-parent",
                "second.span",
                base + 200L,
                base + 1000L,
                null,
                null
        );
        TraceSpan okTrace = buildSpan(
                "trace-ok",
                "span-ok",
                null,
                "ok.span",
                base + 100L,
                base + 600L,
                "OK",
                "{}"
        );

        service.record(Arrays.asList(null, blank, noTrace));
        service.record(List.of(noRootFirst, noRootSecond, okTrace));

        assertNull(service.detail(" "));
        assertEquals(1, service.list(null, null, 0, 1).size());

        TraceModels.TraceDetail noRoot = service.detail("trace-no-root");
        assertEquals("first.span", noRoot.rootName());
        assertEquals("OK", noRoot.status());
        assertTrue(noRoot.spans().get(0).attributes().isEmpty());
        assertTrue(noRoot.spans().get(0).events().isEmpty());

        TraceModels.TraceDetail ok = service.detail("trace-ok");
        assertEquals("OK", ok.status());

        assertTrue(
                exporter.export(Collections.singletonList(null))
                        .join(5, TimeUnit.SECONDS)
                        .isSuccess()
        );

        List<SpanData> fallbackSpans = captureSpans(
                Resource.empty(),
                "fallback.operation"
        );
        assertTrue(
                exporter.export(fallbackSpans)
                        .join(5, TimeUnit.SECONDS)
                        .isSuccess()
        );

        String fallbackTraceId = fallbackSpans.get(0).getTraceId();
        assertEquals(
                "bluestreams-backend",
                service.detail(fallbackTraceId).service()
        );

        TraceArchiveExporter broken = new TraceArchiveExporter();
        broken.objectMapper = new ObjectMapper();
        assertFalse(
                broken.export(fallbackSpans)
                        .join(5, TimeUnit.SECONDS)
                        .isSuccess()
        );

        TraceArchiveExporter noMapper = new TraceArchiveExporter();
        noMapper.archiveService = service;
        assertTrue(
                noMapper.export(
                                captureSpans(
                                        Resource.empty(),
                                        "mapper.failure.operation"
                                )
                        )
                        .join(5, TimeUnit.SECONDS)
                        .isSuccess()
        );
    }

    private TraceSpan buildSpan(
            String traceId,
            String spanId,
            String parentSpanId,
            String name,
            long start,
            long end,
            String status,
            String attributes
    ) {
        TraceSpan span = new TraceSpan();
        span.traceId = traceId;
        span.spanId = spanId;
        span.parentSpanId = parentSpanId;
        span.serviceName = "test-service";
        span.name = name;
        span.startEpochNanos = start;
        span.endEpochNanos = end;
        span.durationMicros = (end - start) / 1_000L;
        span.statusCode = status;
        span.attributes = attributes;
        span.events = attributes;
        return span;
    }

    private List<SpanData> captureSpans(Resource resource, String name) {
        List<SpanData> captured = new ArrayList<>();
        SpanExporter collecting = new SpanExporter() {
            @Override
            public CompletableResultCode export(Collection<SpanData> spans) {
                captured.addAll(spans);
                return CompletableResultCode.ofSuccess();
            }

            @Override
            public CompletableResultCode flush() {
                return CompletableResultCode.ofSuccess();
            }

            @Override
            public CompletableResultCode shutdown() {
                return CompletableResultCode.ofSuccess();
            }
        };

        SdkTracerProvider provider = SdkTracerProvider.builder()
                .setResource(resource)
                .setSampler(Sampler.alwaysOn())
                .addSpanProcessor(SimpleSpanProcessor.create(collecting))
                .build();

        try (provider) {
            provider.get("test").spanBuilder(name).startSpan().end();
        }

        return captured;
    }
}
