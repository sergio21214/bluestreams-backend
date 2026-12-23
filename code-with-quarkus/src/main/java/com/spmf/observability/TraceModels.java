package com.spmf.observability;

import java.util.List;
import java.util.Map;

public final class TraceModels {

    private TraceModels() {
    }

    public record TraceSummary(
            String traceId,
            String rootName,
            String service,
            String startTime,
            double durationMs,
            int spanCount,
            int errorCount,
            String status
    ) {
    }

    public record TraceSpanView(
            String spanId,
            String parentSpanId,
            String name,
            String service,
            String kind,
            String startTime,
            double startOffsetMs,
            double durationMs,
            String status,
            String statusMessage,
            Map<String, Object> attributes,
            List<Map<String, Object>> events
    ) {
    }

    public record TraceDetail(
            String traceId,
            String rootName,
            String service,
            String status,
            String startTime,
            double durationMs,
            int spanCount,
            int errorCount,
            List<TraceSpanView> spans
    ) {
    }
}
