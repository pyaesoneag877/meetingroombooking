package com.example.meetingroombooking.notification.email;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Starts sending right after the booking transaction has committed, on a thread of its own. */
@Slf4j
@Component
public class EmailDispatchTrigger {

    private static final int BATCH = 50;

    private final EmailDispatchService dispatcher;
    private final boolean enabled;
    private final AtomicBoolean queued = new AtomicBoolean();
    private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "email-dispatch");
        thread.setDaemon(true);
        return thread;
    });

    public EmailDispatchTrigger(EmailDispatchService dispatcher,
                                @Value("${app.mail.dispatch-after-commit:true}") boolean enabled) {
        this.dispatcher = dispatcher;
        this.enabled = enabled;
    }

    public void requestAfterCommit() {
        if (!enabled) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    submit();
                }
            });
        } else {
            submit();
        }
    }

    // several requests close together share one run
    private void submit() {
        if (queued.compareAndSet(false, true)) {
            executor.execute(() -> {
                queued.set(false);
                try {
                    dispatcher.dispatchPending(BATCH);
                } catch (RuntimeException ex) {
                    log.error("Sending the queued emails failed", ex);
                }
            });
        }
    }

    @PreDestroy
    void shutdown() {
        executor.shutdown();
    }
}