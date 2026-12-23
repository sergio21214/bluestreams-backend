package com.spmf.observability;

import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

@Entity
@Table(
        name = "trace_span",
        indexes = {
                @Index(name = "idx_trace_span_trace", columnList = "trace_id"),
                @Index(name = "idx_trace_span_start", columnList = "start_epoch_nanos")
        }
)
public class TraceSpan extends PanacheEntity {

    @Column(name = "trace_id", nullable = false, length = 32)
    public String traceId;

    @Column(name = "span_id", nullable = false, length = 16)
    public String spanId;

    @Column(name = "parent_span_id", length = 16)
    public String parentSpanId;

    @Column(name = "service_name", nullable = false, length = 128)
    public String serviceName;

    @Column(nullable = false, length = 255)
    public String name;

    @Column(length = 24)
    public String kind;

    @Column(name = "start_epoch_nanos", nullable = false)
    public long startEpochNanos;

    @Column(name = "end_epoch_nanos", nullable = false)
    public long endEpochNanos;

    @Column(name = "duration_micros", nullable = false)
    public long durationMicros;

    @Column(name = "status_code", length = 16)
    public String statusCode;

    @Column(name = "status_message", length = 500)
    public String statusMessage;

    @Column(length = 65535)
    public String attributes;

    @Column(length = 65535)
    public String events;
}
