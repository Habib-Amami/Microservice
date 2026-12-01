package org.example.achat.payment.infrastructure.persistence;

import org.example.achat.payment.domain.Settlement;
import org.example.achat.payment.domain.SettlementStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface SettlementRepository extends JpaRepository<Settlement, Long> {

    List<Settlement> findByFactureIdOrderByIdReglementAsc(Long factureId);

    List<Settlement> findByFactureIdAndStatusOrderByIdReglementAsc(
            Long factureId, SettlementStatus status);

    List<Settlement> findByStatusOrderByIdReglementAsc(SettlementStatus status);

    List<Settlement> findByDateReglementBetween(LocalDate startDate, LocalDate endDate);

    Optional<Settlement> findByIdempotencyKey(String idempotencyKey);

    @Query("""
            select coalesce(sum(s.montantPaye), 0)
            from Settlement s
            where s.factureId = :invoiceId
              and s.status = :status
            """)
    float getPaidForInvoice(
            @Param("invoiceId") Long invoiceId,
            @Param("status") SettlementStatus status);

    @Query("""
            select coalesce(sum(s.montantPaye), 0)
            from Settlement s
            where s.factureId = :invoiceId
              and s.status = :status
              and s.idReglement <> :excludeId
            """)
    float getPaidForInvoiceExcluding(
            @Param("invoiceId") Long invoiceId,
            @Param("status") SettlementStatus status,
            @Param("excludeId") Long excludeId);
}
