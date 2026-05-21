package com.wallet.event;

import java.math.BigDecimal;

/**
 * Spring application event published after a successful transfer.
 *
 * <p>Used by {@link com.wallet.listener.CacheInvalidationListener}
 * to perform AFTER_COMMIT cache invalidation for both the source and
 * target accounts' first-page cache.
 */
public class TransferCompletedEvent {

    private final String eventId;
    private final Long transactionId;
    private final Long fromAccountId;
    private final Long toAccountId;
    private final BigDecimal amount;
    private final String status;
    private final String eventType;

    public TransferCompletedEvent(String eventId, Long transactionId,
                                  Long fromAccountId, Long toAccountId,
                                  BigDecimal amount, String status, String eventType) {
        this.eventId = eventId;
        this.transactionId = transactionId;
        this.fromAccountId = fromAccountId;
        this.toAccountId = toAccountId;
        this.amount = amount;
        this.status = status;
        this.eventType = eventType;
    }

    public String getEventId() {
        return eventId;
    }
    public Long getTransactionId() {
        return transactionId;
    }
    public Long getFromAccountId() {
        return fromAccountId;
    }
    public Long getToAccountId() {
        return toAccountId;
    }
    public BigDecimal getAmount() {
        return amount;
    }
    public String getStatus() {
        return status;
    }
    public String getEventType() {
        return eventType;
    }
}
