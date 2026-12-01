package org.example.achat.payment.application;

import org.example.achat.payment.api.dto.SettlementResponse;

public record SettlementWriteResult(boolean created, SettlementResponse settlement) {
}
