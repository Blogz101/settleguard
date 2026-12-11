package com.blogz.settleguard.common;

import com.blogz.settleguard.account.Account;
import com.blogz.settleguard.account.AccountRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
@Profile("!test")
public class DataSeeder implements CommandLineRunner {

    private final AccountRepository accountRepository;

    public DataSeeder(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    @Override
    public void run(String... args) {
        if (accountRepository.count() == 0) {
            accountRepository.save(new Account("merchant_lagos", "NGN", new BigDecimal("500000.0000")));
            accountRepository.save(new Account("logistics_partner", "NGN", new BigDecimal("75000.0000")));
            accountRepository.save(new Account("escrow_reserve", "NGN", new BigDecimal("1200000.0000")));
        }
    }
}
