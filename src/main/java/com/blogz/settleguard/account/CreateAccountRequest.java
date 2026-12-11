package com.blogz.settleguard.account;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record CreateAccountRequest(
    @NotBlank @Size(min = 3, max = 64) String ownerHandle,
    @NotBlank @Size(min = 3, max = 3) String currency,
    @NotNull @DecimalMin("0.00") BigDecimal initialBalance
) {}
