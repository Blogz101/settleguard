package com.blogz.settleguard;

import com.blogz.settleguard.account.Account;
import com.blogz.settleguard.account.AccountRepository;
import com.blogz.settleguard.account.LedgerRepository;
import com.blogz.settleguard.transfer.TransferRequest;
import com.blogz.settleguard.transfer.TransferResponse;
import com.blogz.settleguard.transfer.TransferService;
import com.blogz.settleguard.transfer.TransferService.IdempotencyConflictException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class TransferConcurrencyTest {

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private LedgerRepository ledgerRepository;

    @Autowired
    private TransferService transferService;

    @BeforeEach
    void setup() {
        ledgerRepository.deleteAll();
        accountRepository.deleteAll();
        accountRepository.save(new Account("sender_acc", "NGN", new BigDecimal("10000.0000")));
        accountRepository.save(new Account("receiver_acc", "NGN", new BigDecimal("0.0000")));
    }

    @Test
    void shouldDebitOnlyOnceUnderParallelRetriesWithSameIdempotencyKey() throws InterruptedException {
        int threads = 10;
        String idempotencyKey = "retry-" + UUID.randomUUID();
        TransferRequest request = new TransferRequest("sender_acc", "receiver_acc", new BigDecimal("2500.00"));

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<TransferResponse>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await();
                return transferService.executeTransfer(idempotencyKey, request);
            }));
        }

        ready.await();
        start.countDown();

        int settledCount = 0;
        for (Future<TransferResponse> future : futures) {
            try {
                TransferResponse res = future.get();
                if (res != null) {
                    settledCount++;
                }
            } catch (ExecutionException ex) {
                assertTrue(ex.getCause() instanceof IdempotencyConflictException);
            }
        }
        pool.shutdown();

        Account updatedSender = accountRepository.findByOwnerHandle("sender_acc").orElseThrow();
        Account updatedReceiver = accountRepository.findByOwnerHandle("receiver_acc").orElseThrow();

        assertTrue(settledCount >= 1);
        assertEquals(0, new BigDecimal("7500.0000").compareTo(updatedSender.getBalance()));
        assertEquals(0, new BigDecimal("2500.0000").compareTo(updatedReceiver.getBalance()));
        assertEquals(2, ledgerRepository.count(), "Must record exactly one DEBIT and one CREDIT entry");
    }

    @Test
    void shouldRejectReusedIdempotencyKeyWithModifiedPayload() {
        String key = "key-" + UUID.randomUUID();
        transferService.executeTransfer(key, new TransferRequest("sender_acc", "receiver_acc", new BigDecimal("1000.00")));

        TransferRequest tampered = new TransferRequest("sender_acc", "receiver_acc", new BigDecimal("9000.00"));
        assertThrows(IdempotencyConflictException.class, () -> transferService.executeTransfer(key, tampered));
    }
}
