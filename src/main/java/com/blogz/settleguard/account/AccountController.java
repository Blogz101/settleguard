package com.blogz.settleguard.account;

import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1")
public class AccountController {

    private final AccountRepository accountRepository;
    private final LedgerRepository ledgerRepository;

    public AccountController(AccountRepository accountRepository, LedgerRepository ledgerRepository) {
        this.accountRepository = accountRepository;
        this.ledgerRepository = ledgerRepository;
    }

    @GetMapping("/accounts")
    public List<Account> listAccounts() {
        return accountRepository.findAll(Sort.by(Sort.Direction.ASC, "createdAt"));
    }

    @PostMapping("/accounts")
    public ResponseEntity<Account> createAccount(@Valid @RequestBody CreateAccountRequest request) {
        String normalizedHandle = request.ownerHandle().trim().toLowerCase();
        if (accountRepository.existsByOwnerHandle(normalizedHandle)) {
            throw new IllegalArgumentException("Account handle already exists: " + normalizedHandle);
        }
        Account saved = accountRepository.save(
                new Account(normalizedHandle, request.currency(), request.initialBalance())
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @GetMapping("/accounts/{handle}/ledger")
    public List<LedgerEntryView> accountLedger(@PathVariable String handle) {
        Account account = accountRepository.findByOwnerHandle(handle.trim().toLowerCase())
                .orElseThrow(() -> new IllegalArgumentException("Account not found: " + handle));

        return ledgerRepository.findByAccountIdOrderByCreatedAtDesc(account.getId()).stream()
                .map(entry -> new LedgerEntryView(
                        entry.getId(),
                        entry.getTransactionRef(),
                        account.getOwnerHandle(),
                        entry.getEntryType().name(),
                        entry.getAmount(),
                        entry.getCreatedAt()
                ))
                .toList();
    }

    @GetMapping("/ledger")
    public List<LedgerEntryView> recentLedger() {
        Map<UUID, String> handleMap = accountRepository.findAll().stream()
                .collect(Collectors.toMap(Account::getId, Account::getOwnerHandle));

        return ledgerRepository.findTop30ByOrderByCreatedAtDesc().stream()
                .map(entry -> new LedgerEntryView(
                        entry.getId(),
                        entry.getTransactionRef(),
                        handleMap.getOrDefault(entry.getAccountId(), "unknown"),
                        entry.getEntryType().name(),
                        entry.getAmount(),
                        entry.getCreatedAt()
                ))
                .toList();
    }
}
