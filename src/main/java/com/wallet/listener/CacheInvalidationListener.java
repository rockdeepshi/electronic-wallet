package com.wallet.listener;

import com.wallet.cache.TransactionFirstPageCache;
import com.wallet.event.TransferCompletedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Listens for {@link TransferCompletedEvent} and invalidates the first-page
 * transaction cache for both the source and target accounts.
 *
 * <p>Uses {@link TransactionPhase#AFTER_COMMIT} so cache deletion only happens
 * after the database transaction is guaranteed to have persisted successfully.
 */
@Component
public class CacheInvalidationListener {

    private static final Logger log = LoggerFactory.getLogger(CacheInvalidationListener.class);

    private final TransactionFirstPageCache firstPageCache;

    public CacheInvalidationListener(TransactionFirstPageCache firstPageCache) {
        this.firstPageCache = firstPageCache;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onTransferCompleted(TransferCompletedEvent event) {
        log.info("AFTER_COMMIT: invalidating first-page cache for fromAccount={}, toAccount={}",
                event.getFromAccountId(), event.getToAccountId());
        firstPageCache.invalidate(event.getFromAccountId());
        firstPageCache.invalidate(event.getToAccountId());
    }
}
