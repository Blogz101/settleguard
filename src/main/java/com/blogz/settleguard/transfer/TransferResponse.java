package com.blogz.settleguard.transfer;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TransferResponse(
    UUID transactionRef,
    String sourceHandle,
    String destinationHandle,
    BigDecimal amount,
    String status,
    boolean replayedFromCache,
    Instant settledAt
) {}
