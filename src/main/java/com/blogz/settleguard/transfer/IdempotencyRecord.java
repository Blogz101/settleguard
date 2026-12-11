package com.blogz.settleguard.transfer;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "idempotency_records")
public class IdempotencyRecord {

    @Id
    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Column(name = "request_hash", nullable = false, length = 64)
    private String requestHash;

    @Column(name = "response_payload", nullable = false, columnDefinition = "TEXT")
    private String responsePayload;

    @Column(name = "status_code", nullable = false)
    private int statusCode;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected IdempotencyRecord() {}

    public IdempotencyRecord(String idempotencyKey, String requestHash, String responsePayload, int statusCode) {
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
        this.responsePayload = responsePayload;
        this.statusCode = statusCode;
        this.createdAt = Instant.now();
    }

    public String getRequestHash() { return requestHash; }
    public String getResponsePayload() { return responsePayload; }
    public int getStatusCode() { return statusCode; }
}
