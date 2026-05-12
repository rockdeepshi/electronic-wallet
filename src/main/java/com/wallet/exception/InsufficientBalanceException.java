package com.wallet.exception;

/**
 * Exception thrown when balance is insufficient for an operation.
 */
public class InsufficientBalanceException extends RuntimeException {

    public InsufficientBalanceException(String message) {
        super(message);
    }
}