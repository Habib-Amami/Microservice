package org.example.achat.payment.application;

/**
 * A write conflicts with the current settlement state: a reused idempotency
 * key, an amount above the outstanding balance, or a reversed settlement.
 */
public class SettlementConflictException extends RuntimeException {

    public SettlementConflictException(String message) {
        super(message);
    }
}
