package com.blogz.settleguard.account;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record LedgerEntryView(
    UUID id,
    UUID transactionRef,
    String ownerHandle,
    String entryType,
    BigDecimal amount,
    Instant createdAt
) {}
