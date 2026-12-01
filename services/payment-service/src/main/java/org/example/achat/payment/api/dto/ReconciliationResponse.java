package org.example.achat.payment.api.dto;

import java.time.LocalDate;

/**
 * Payment-side reconciliation for a settlement-date range. Invoice totals come
 * from Procurement; settled totals exclude reversed settlements and
 * settlements attached to archived invoices.
 */
public record ReconciliationResponse(
        LocalDate startDate,
        LocalDate endDate,
        float invoiceTotal,
        float settledTotal,
        float outstandingTotal,
        float recoveryRate,
        int activeSettlements,
        int reversedSettlements) {
}
