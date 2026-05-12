package com.wallet.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;

/**
 * DTO for account balance response.
 */
@Data
@AllArgsConstructor
public class BalanceResponse {
    private Long accountId;
    private BigDecimal balance;
    private String currency;
}