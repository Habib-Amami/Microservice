package org.example.achat.payment.api.dto;

import org.example.achat.payment.domain.SettlementStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record SettlementResponse(
        Long idReglement,
        float montantPaye,
        float montantRestant,
        Boolean payee,
        LocalDate dateReglement,
        Long factureId,
        SettlementStatus status,
        LocalDateTime reversedAt,
        String reversalReason) {
}
