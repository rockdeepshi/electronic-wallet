package com.wallet.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * DTO for authentication response containing JWT token.
 */
@Data
@AllArgsConstructor
public class AuthResponse {
    private String token;
    private String type = "Bearer";
    private Long userId;
    private String publicUserId;
    private String username;
}