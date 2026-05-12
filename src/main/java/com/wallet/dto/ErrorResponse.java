package com.wallet.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * Generic API error response.
 */
@Data
@AllArgsConstructor
public class ErrorResponse {
    private int status;
    private String message;
    private String timestamp;
}