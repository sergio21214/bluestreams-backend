package com.spmf.observability;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.sdk.common.CompletableResultCode;
import io.opentelemetry.sdk.trace.data.EventData;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.export.SpanExporter;
import io.quarkus.arc.Unremovable;
import io.quarkus.logging.Log;
import io.quarkus.runtime.Startup;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@Startup
@ApplicationScoped
@Unremovable
public class TraceArchiveExporter implements SpanExporter {

    private static final String DEFAULT_SERVICE = "bluestreams-backend";
    private static final int MAX_ATTRIBUTE_LENGTH = 600;
    private static final int MAX_EVENTS = 20;
    private static final Pattern SENSITIVE_KEY = Pattern.compile(
            "(?i)(password|passwd|secret|token|authorization|cookie|api[-_]?key|credential)"
    );

    @Inject
    TraceArchiveService archiveService;

    @Inject
    ObjectMapper objectMapper;

    @Override
    public CompletableResultCode export(Collection<SpanData> spans) {
        if (spans == null || spans.isEmpty()) {
            return CompletableResultCode.ofSuccess();
        }

        try {
            List<TraceSpan> rows = new ArrayList<>(spans.size());

            for (SpanData span : spans) {
                if (span == null || span.getTraceId() == null
                        || span.getTraceId().isBlank()) {
                    continue;
                }

                TraceSpan row = toEntity(span);
                rows.add(row);
            }

            if (!rows.isEmpty()) {
                archiveService.record(rows);
            }

            return CompletableResultCode.ofSuccess();
        } catch (Exception e) {
            Log.warn("Could not archive OpenTelemetry spans", e);
            return CompletableResultCode.ofFailure();
        }
    }

    @Override
    public CompletableResultCode flush() {
        return CompletableResultCode.ofSuccess();
    }

    @Override
    public CompletableResultCode shutdown() {
        return CompletableResultCode.ofSuccess();
    }

    private TraceSpan toEntity(SpanData data) {
        TraceSpan span = new TraceSpan();

        span.traceId = truncate(data.getTraceId(), 32);
        span.spanId = truncate(data.getSpanId(), 16);
        span.parentSpanId = blankToNull(truncate(data.getParentSpanId(), 16));
        span.serviceName = truncate(serviceName(data), 128);
        span.name = truncate(data.getName(), 255);
        span.kind = truncate(
                data.getKind() == null ? null : data.getKind().name(),
                24
        );
        span.startEpochNanos = data.getStartEpochNanos();
        span.endEpochNanos = Math.max(
                data.getStartEpochNanos(),
                data.getEndEpochNanos()
        );
        span.durationMicros = Math.max(
                0L,
                (span.endEpochNanos - span.startEpochNanos) / 1_000L
        );

        StatusCode statusCode = data.getStatus() == null
                ? StatusCode.UNSET
                : data.getStatus().getStatusCode();
        span.statusCode = statusCode.name();
        span.statusMessage = truncate(
                data.getStatus() == null ? null : data.getStatus().getDescription(),
                500
        );

        span.attributes = toJson(attributes(data.getAttributes()));
        span.events = toJson(events(data.getEvents()));

        return span;
    }

    private String serviceName(SpanData data) {
        if (data.getResource() == null) {
            return DEFAULT_SERVICE;
        }

        String name = data.getResource().getAttribute(
                AttributeKey.stringKey("service.name")
        );

        return name == null || name.isBlank() ? DEFAULT_SERVICE : name;
    }

    private Map<String, Object> attributes(Attributes attributes) {
        Map<String, Object> result = new LinkedHashMap<>();

        if (attributes == null) {
            return result;
        }

        attributes.forEach((key, value) ->
                result.put(
                        key.getKey(),
                        sanitizeValue(key.getKey(), value)
                )
        );

        return result;
    }

    private List<Map<String, Object>> events(List<EventData> events) {
        List<Map<String, Object>> result = new ArrayList<>();

        if (events == null || events.isEmpty()) {
            return result;
        }

        for (EventData event : events) {
            if (result.size() >= MAX_EVENTS) {
                break;
            }

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", truncate(event.getName(), 255));
            item.put("time", TraceArchiveService.epochNanos(
                    java.time.Instant.ofEpochSecond(
                            0,
                            event.getEpochNanos()
                    )
            ));
            item.put("attributes", attributes(event.getAttributes()));
            result.add(item);
        }

        return result;
    }

    private Object sanitizeValue(String key, Object value) {
        if (key != null && SENSITIVE_KEY.matcher(key).find()) {
            return "[redacted]";
        }

        if (value instanceof Number || value instanceof Boolean) {
            return value;
        }

        if (value == null) {
            return null;
        }

        if (value instanceof Collection<?> collection) {
            List<String> values = new ArrayList<>(collection.size());

            for (Object item : collection) {
                values.add(
                        truncate(
                                String.valueOf(item),
                                MAX_ATTRIBUTE_LENGTH
                        )
                );
            }

            return values;
        }

        return truncate(String.valueOf(value), MAX_ATTRIBUTE_LENGTH);
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            return "{}";
        }
    }

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }

        return value.length() <= maxLength
                ? value
                : value.substring(0, maxLength);
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
