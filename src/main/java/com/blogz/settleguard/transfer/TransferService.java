package com.blogz.settleguard.transfer;

import com.blogz.settleguard.account.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class TransferService {

    private final AccountRepository accountRepository;
    private final LedgerRepository ledgerRepository;
    private final IdempotencyRepository idempotencyRepository;
    private final ObjectMapper objectMapper;

    public TransferService(
            AccountRepository accountRepository,
            LedgerRepository ledgerRepository,
            IdempotencyRepository idempotencyRepository,
            ObjectMapper objectMapper) {
        this.accountRepository = accountRepository;
        this.ledgerRepository = ledgerRepository;
        this.idempotencyRepository = idempotencyRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public TransferResponse executeTransfer(String idempotencyKey, TransferRequest request) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("Idempotency-Key header is required");
        }

        String sourceHandle = request.sourceHandle().trim().toLowerCase();
        String destinationHandle = request.destinationHandle().trim().toLowerCase();

        if (sourceHandle.equals(destinationHandle)) {
            throw new IllegalArgumentException("Source and destination accounts cannot be identical");
        }

        String payloadHash = computeHash(sourceHandle, destinationHandle, request);
        var existingRecord = idempotencyRepository.findById(idempotencyKey);

        if (existingRecord.isPresent()) {
            IdempotencyRecord record = existingRecord.get();
            if (!record.getRequestHash().equals(payloadHash)) {
                throw new IdempotencyConflictException("Idempotency-Key reused with modified payload");
            }
            TransferResponse cached = deserialize(record.getResponsePayload());
            return new TransferResponse(
                    cached.transactionRef(),
                    cached.sourceHandle(),
                    cached.destinationHandle(),
                    cached.amount(),
                    cached.status(),
                    true,
                    cached.settledAt()
            );
        }

        Account source = accountRepository.findByOwnerHandle(sourceHandle)
                .orElseThrow(() -> new IllegalArgumentException("Source account not found: " + sourceHandle));
        Account destination = accountRepository.findByOwnerHandle(destinationHandle)
                .orElseThrow(() -> new IllegalArgumentException("Destination account not found: " + destinationHandle));

        if (!source.getCurrency().equals(destination.getCurrency())) {
            throw new IllegalArgumentException("Cross-currency transfers require FX conversion");
        }

        source.debit(request.amount());
        destination.credit(request.amount());

        UUID txRef = UUID.randomUUID();
        ledgerRepository.save(new LedgerEntry(txRef, source.getId(), LedgerEntry.EntryType.DEBIT, request.amount()));
        ledgerRepository.save(new LedgerEntry(txRef, destination.getId(), LedgerEntry.EntryType.CREDIT, request.amount()));

        TransferResponse response = new TransferResponse(
                txRef,
                source.getOwnerHandle(),
                destination.getOwnerHandle(),
                request.amount(),
                "SETTLED",
                false,
                Instant.now()
        );

        try {
            idempotencyRepository.saveAndFlush(
                    new IdempotencyRecord(idempotencyKey, payloadHash, serialize(response), 201)
            );
        } catch (DataIntegrityViolationException ex) {
            throw new IdempotencyConflictException("Concurrent request in flight for Idempotency-Key");
        }

        return response;
    }

    private String computeHash(String sourceHandle, String destinationHandle, TransferRequest req) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String raw = sourceHandle + "|" + destinationHandle + "|" + req.amount().stripTrailingZeros().toPlainString();
            return HexFormat.of().formatHex(digest.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private String serialize(TransferResponse response) {
        try {
            return objectMapper.writeValueAsString(response);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize transfer response", e);
        }
    }

    private TransferResponse deserialize(String json) {
        try {
            return objectMapper.readValue(json, TransferResponse.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to read cached idempotency response", e);
        }
    }

    public static class IdempotencyConflictException extends RuntimeException {
        public IdempotencyConflictException(String message) { super(message); }
    }
}
