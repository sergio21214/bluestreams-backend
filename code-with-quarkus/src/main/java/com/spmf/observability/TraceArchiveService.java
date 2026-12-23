package com.spmf.observability;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.runtime.Startup;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.HashMap;

@Startup
@ApplicationScoped
public class TraceArchiveService {

    private static final int RECENT_SPAN_SCAN_LIMIT = 4000;
    private static final int MAX_LIST_LIMIT = 100;

    @Inject
    ObjectMapper objectMapper;

    @ConfigProperty(
            name = "observability.traces.retention-hours",
            defaultValue = "24"
    )
    long retentionHours;

    @Transactional
    public void record(List<TraceSpan> spans) {
        if (spans == null || spans.isEmpty()) {
            return;
        }

        for (TraceSpan span : spans) {
            if (span == null || span.traceId == null || span.traceId.isBlank()) {
                continue;
            }

            span.persist();
        }

        long cutoff = epochNanos(
                Instant.now().minus(Duration.ofHours(Math.max(1, retentionHours)))
        );

        TraceSpan.delete("endEpochNanos < ?1", cutoff);
    }

    public List<TraceModels.TraceSummary> list(
            String service,
            String name,
            long minDurationMs,
            int limit
    ) {
        int safeLimit = Math.max(1, Math.min(limit, MAX_LIST_LIMIT));

        StringBuilder filter = new StringBuilder("1 = 1");
        Map<String, Object> params = new HashMap<>();

        if (service != null && !service.isBlank()) {
            filter.append(" and serviceName = :service");
            params.put("service", service.trim());
        }

        if (name != null && !name.isBlank()) {
            filter.append(" and lower(name) like :name");
            params.put("name", "%" + name.trim().toLowerCase() + "%");
        }

        filter.append(" order by startEpochNanos desc, id desc");

        List<TraceSpan> recent = TraceSpan.find(filter.toString(), params)
                .range(0, RECENT_SPAN_SCAN_LIMIT)
                .list();

        Map<String, List<TraceSpan>> grouped = new LinkedHashMap<>();

        for (TraceSpan span : recent) {
            grouped.computeIfAbsent(span.traceId, ignored -> new ArrayList<>())
                    .add(span);
        }

        List<TraceModels.TraceSummary> result = new ArrayList<>();

        for (Map.Entry<String, List<TraceSpan>> entry : grouped.entrySet()) {
            TraceModels.TraceSummary summary = summarize(
                    entry.getKey(),
                    entry.getValue()
            );

            if (summary.durationMs() < minDurationMs) {
                continue;
            }

            result.add(summary);

            if (result.size() >= safeLimit) {
                break;
            }
        }

        return result;
    }

    public TraceModels.TraceDetail detail(String traceId) {
        if (traceId == null || traceId.isBlank()) {
            return null;
        }

        List<TraceSpan> spans = TraceSpan.find(
                "traceId = ?1 order by startEpochNanos asc, id asc",
                traceId.trim()
        ).list();

        if (spans.isEmpty()) {
            return null;
        }

        long minStart = spans.stream()
                .mapToLong(span -> span.startEpochNanos)
                .min()
                .orElse(0L);
        long maxEnd = spans.stream()
                .mapToLong(span -> span.endEpochNanos)
                .max()
                .orElse(minStart);

        TraceSpan root = rootSpan(spans);

        int errorCount = (int) spans.stream()
                .filter(this::isError)
                .count();

        List<TraceModels.TraceSpanView> views = new ArrayList<>();

        for (TraceSpan span : spans) {
            double offsetMs = Math.max(
                    0.0,
                    (span.startEpochNanos - minStart) / 1_000_000.0
            );

            views.add(new TraceModels.TraceSpanView(
                    span.spanId,
                    blankToNull(span.parentSpanId),
                    span.name,
                    span.serviceName,
                    span.kind,
                    instant(span.startEpochNanos).toString(),
                    offsetMs,
                    span.durationMicros / 1000.0,
                    span.statusCode,
                    blankToNull(span.statusMessage),
                    parseAttributes(span.attributes),
                    parseEvents(span.events)
            ));
        }

        return new TraceModels.TraceDetail(
                traceId.trim(),
                root.name,
                root.serviceName,
                errorCount > 0 ? "ERROR" : "OK",
                instant(minStart).toString(),
                (maxEnd - minStart) / 1_000_000.0,
                spans.size(),
                errorCount,
                views
        );
    }

    private TraceModels.TraceSummary summarize(
            String traceId,
            List<TraceSpan> spans
    ) {
        long minStart = spans.stream()
                .mapToLong(span -> span.startEpochNanos)
                .min()
                .orElse(0L);
        long maxEnd = spans.stream()
                .mapToLong(span -> span.endEpochNanos)
                .max()
                .orElse(minStart);

        TraceSpan root = rootSpan(spans);

        int errorCount = (int) spans.stream()
                .filter(this::isError)
                .count();

        return new TraceModels.TraceSummary(
                traceId,
                root.name,
                root.serviceName,
                instant(minStart).toString(),
                (maxEnd - minStart) / 1_000_000.0,
                spans.size(),
                errorCount,
                errorCount > 0 ? "ERROR" : "OK"
        );
    }

    private TraceSpan rootSpan(List<TraceSpan> spans) {
        return spans.stream()
                .filter(span -> span.parentSpanId == null
                        || span.parentSpanId.isBlank())
                .findFirst()
                .orElseGet(() -> spans.stream()
                        .min((left, right) -> Long.compare(
                                left.startEpochNanos,
                                right.startEpochNanos
                        ))
                        .orElse(spans.get(0)));
    }

    private boolean isError(TraceSpan span) {
        return "ERROR".equalsIgnoreCase(span.statusCode);
    }

    private Map<String, Object> parseAttributes(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }

        try {
            return objectMapper.readValue(
                    json,
                    new TypeReference<Map<String, Object>>() {
                    }
            );
        } catch (Exception e) {
            return Map.of();
        }
    }

    private List<Map<String, Object>> parseEvents(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }

        try {
            return objectMapper.readValue(
                    json,
                    new TypeReference<List<Map<String, Object>>>() {
                    }
            );
        } catch (Exception e) {
            return List.of();
        }
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private Instant instant(long epochNanos) {
        long seconds = Math.floorDiv(epochNanos, 1_000_000_000L);
        long nanos = Math.floorMod(epochNanos, 1_000_000_000L);
        return Instant.ofEpochSecond(seconds, nanos);
    }

    public static long epochNanos(Instant instant) {
        return instant.getEpochSecond() * 1_000_000_000L + instant.getNano();
    }
}
