package org.example.achat.payment.application;

import feign.FeignException;
import org.example.achat.payment.api.dto.InvoiceEligibilityResponse;
import org.example.achat.payment.api.dto.InvoiceTotalResponse;
import org.example.achat.payment.api.dto.ReconciliationResponse;
import org.example.achat.payment.api.dto.SettlementRequest;
import org.example.achat.payment.api.dto.SettlementResponse;
import org.example.achat.payment.domain.Settlement;
import org.example.achat.payment.domain.SettlementStatus;
import org.example.achat.payment.infrastructure.client.InvoiceClient;
import org.example.achat.payment.infrastructure.persistence.SettlementRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@Service
@Transactional
public class SettlementApplicationService {

    private static final float AMOUNT_TOLERANCE = 0.001f;
    private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 128;
    private static final String DEFAULT_REVERSAL_REASON = "REVERSED_BY_CLIENT";

    private final SettlementRepository repository;
    private final InvoiceClient invoiceClient;

    public SettlementApplicationService(SettlementRepository repository, InvoiceClient invoiceClient) {
        this.repository = repository;
        this.invoiceClient = invoiceClient;
    }

    @Transactional(readOnly = true)
    public List<SettlementResponse> findAll(boolean includeReversed) {
        List<Settlement> settlements = includeReversed
                ? repository.findAll(Sort.by(Sort.Direction.ASC, "idReglement"))
                : repository.findByStatusOrderByIdReglementAsc(SettlementStatus.ACTIVE);
        return settlements.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public SettlementResponse findById(Long id) {
        return toResponse(repository.findById(id).orElseThrow(() -> new SettlementNotFoundException(id)));
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public SettlementWriteResult create(SettlementRequest request, String rawIdempotencyKey) {
        String idempotencyKey = normalizeIdempotencyKey(rawIdempotencyKey);
        if (idempotencyKey != null) {
            Optional<Settlement> replay = repository.findByIdempotencyKey(idempotencyKey);
            if (replay.isPresent()) {
                return replay(replay.get(), request);
            }
        }

        InvoiceEligibilityResponse eligibility = validateInvoiceEligibility(request.factureId());
        validateAmounts(request, eligibility, null);

        Settlement settlement = new Settlement();
        apply(settlement, request);
        settlement.setIdempotencyKey(idempotencyKey);
        try {
            return new SettlementWriteResult(true, toResponse(repository.save(settlement)));
        } catch (DataIntegrityViolationException exception) {
            if (idempotencyKey == null) {
                throw exception;
            }
            return repository.findByIdempotencyKey(idempotencyKey)
                    .map(existing -> replay(existing, request))
                    .orElseThrow(() -> new SettlementConflictException(
                            "A concurrent request already used the same Idempotency-Key"));
        }
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public SettlementResponse update(Long id, SettlementRequest request) {
        Settlement settlement = repository.findById(id)
                .orElseThrow(() -> new SettlementNotFoundException(id));
        if (settlement.getStatus() == SettlementStatus.REVERSED) {
            throw new SettlementConflictException("Reversed settlement cannot be updated");
        }

        InvoiceEligibilityResponse eligibility = validateInvoiceEligibility(request.factureId());
        validateAmounts(request, eligibility, id);

        apply(settlement, request);
        return toResponse(repository.save(settlement));
    }

    /**
     * Settlements are never hard-deleted: the row is marked REVERSED so the
     * audit trail and reporting history stay intact.
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void reverse(Long id) {
        Settlement settlement = repository.findById(id)
                .orElseThrow(() -> new SettlementNotFoundException(id));
        if (settlement.getStatus() == SettlementStatus.REVERSED) {
            throw new SettlementConflictException("Settlement is already reversed");
        }
        settlement.setStatus(SettlementStatus.REVERSED);
        settlement.setReversedAt(LocalDateTime.now());
        settlement.setReversalReason(DEFAULT_REVERSAL_REASON);
        repository.save(settlement);
    }

    @Transactional(readOnly = true)
    public List<SettlementResponse> findByInvoice(Long invoiceId, boolean includeReversed) {
        List<Settlement> settlements = includeReversed
                ? repository.findByFactureIdOrderByIdReglementAsc(invoiceId)
                : repository.findByFactureIdAndStatusOrderByIdReglementAsc(
                        invoiceId, SettlementStatus.ACTIVE);
        return settlements.stream().map(this::toResponse).toList();
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public float getRevenue(LocalDate startDate, LocalDate endDate) {
        validateRange(startDate, endDate);
        return sumEligible(activeSettlementsBetween(startDate, endDate));
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public ReconciliationResponse getReconciliation(LocalDate startDate, LocalDate endDate) {
        validateRange(startDate, endDate);
        List<Settlement> settlements = repository.findByDateReglementBetween(startDate, endDate);
        List<Settlement> active = settlements.stream()
                .filter(settlement -> settlement.getStatus() == SettlementStatus.ACTIVE)
                .toList();
        long reversed = settlements.stream()
                .filter(settlement -> settlement.getStatus() == SettlementStatus.REVERSED)
                .count();

        float settledTotal = sumEligible(active);
        float invoiceTotal = getInvoiceTotal(startDate, endDate).total();
        float outstandingTotal = Math.max(0, invoiceTotal - settledTotal);
        float recoveryRate = invoiceTotal == 0 ? 0 : (settledTotal / invoiceTotal) * 100;
        return new ReconciliationResponse(
                startDate,
                endDate,
                invoiceTotal,
                settledTotal,
                outstandingTotal,
                recoveryRate,
                active.size(),
                (int) reversed);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public float getRecoveryRate(LocalDate startDate, LocalDate endDate) {
        return getReconciliation(startDate, endDate).recoveryRate();
    }

    private SettlementWriteResult replay(Settlement existing, SettlementRequest request) {
        if (!matches(existing, request)) {
            throw new SettlementConflictException(
                    "Idempotency-Key was already used for a different settlement");
        }
        return new SettlementWriteResult(false, toResponse(existing));
    }

    private boolean matches(Settlement existing, SettlementRequest request) {
        return existing.getFactureId().equals(request.factureId())
                && Float.compare(existing.getMontantPaye(), request.montantPaye()) == 0
                && Float.compare(existing.getMontantRestant(), request.montantRestant()) == 0
                && Objects.equals(existing.getPayee(), request.payee())
                && Objects.equals(existing.getDateReglement(), request.dateReglement());
    }

    private InvoiceEligibilityResponse validateInvoiceEligibility(Long invoiceId) {
        InvoiceEligibilityResponse eligibility = fetchEligibility(invoiceId);
        if (!eligibility.eligible()) {
            throw new InvoiceNotEligibleException(eligibility.reasonCode());
        }
        if (eligibility.invoiceTotal() < 0) {
            throw new InvoiceServiceUnavailableException(
                    new IllegalStateException("Procurement service returned a negative invoice total"));
        }
        return eligibility;
    }

    private InvoiceEligibilityResponse fetchEligibility(Long invoiceId) {
        final InvoiceEligibilityResponse eligibility;
        try {
            eligibility = invoiceClient.getPaymentEligibility(invoiceId);
        } catch (FeignException.NotFound exception) {
            throw new InvoiceNotFoundException(invoiceId);
        } catch (FeignException exception) {
            throw new InvoiceServiceUnavailableException(exception);
        }
        if (eligibility == null || !invoiceId.equals(eligibility.invoiceId())) {
            throw new InvoiceServiceUnavailableException(
                    new IllegalStateException("Procurement service returned an invalid eligibility response"));
        }
        return eligibility;
    }

    private void validateAmounts(
            SettlementRequest request,
            InvoiceEligibilityResponse eligibility,
            Long excludedSettlementId) {
        float alreadyPaid = excludedSettlementId == null
                ? repository.getPaidForInvoice(request.factureId(), SettlementStatus.ACTIVE)
                : repository.getPaidForInvoiceExcluding(
                        request.factureId(), SettlementStatus.ACTIVE, excludedSettlementId);
        float outstanding = Math.max(0, eligibility.invoiceTotal() - alreadyPaid);
        float requested = request.montantPaye() + request.montantRestant();
        if (requested > outstanding + AMOUNT_TOLERANCE) {
            throw new SettlementConflictException(
                    "Settlement amounts exceed the outstanding invoice balance of " + outstanding);
        }
    }

    private List<Settlement> activeSettlementsBetween(LocalDate startDate, LocalDate endDate) {
        return repository.findByDateReglementBetween(startDate, endDate).stream()
                .filter(settlement -> settlement.getStatus() == SettlementStatus.ACTIVE)
                .toList();
    }

    private float sumEligible(List<Settlement> settlements) {
        Map<Long, Boolean> eligibilityByInvoice = new HashMap<>();
        float total = 0;
        for (Settlement settlement : settlements) {
            boolean eligible = eligibilityByInvoice.computeIfAbsent(
                    settlement.getFactureId(), this::isInvoicePayable);
            if (eligible) {
                total += settlement.getMontantPaye();
            }
        }
        return total;
    }

    private boolean isInvoicePayable(Long invoiceId) {
        try {
            return fetchEligibility(invoiceId).eligible();
        } catch (InvoiceNotFoundException exception) {
            // A settlement can outlive its invoice reference in reporting:
            // treat a missing invoice as not payable instead of failing the report.
            return false;
        }
    }

    private InvoiceTotalResponse getInvoiceTotal(LocalDate startDate, LocalDate endDate) {
        try {
            InvoiceTotalResponse total = invoiceClient.getInvoiceTotal(startDate, endDate);
            if (total == null) {
                throw new InvoiceServiceUnavailableException(
                        new IllegalStateException("Procurement service returned an empty invoice total"));
            }
            return total;
        } catch (FeignException exception) {
            throw new InvoiceServiceUnavailableException(exception);
        }
    }

    private void validateRange(LocalDate startDate, LocalDate endDate) {
        if (startDate.isAfter(endDate)) {
            throw new IllegalArgumentException("Start date must be before or equal to end date");
        }
    }

    private String normalizeIdempotencyKey(String rawIdempotencyKey) {
        if (rawIdempotencyKey == null) {
            return null;
        }
        String key = rawIdempotencyKey.trim();
        if (key.isEmpty()) {
            return null;
        }
        if (key.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
            throw new IllegalArgumentException(
                    "Idempotency-Key must be at most " + MAX_IDEMPOTENCY_KEY_LENGTH + " characters");
        }
        return key;
    }

    private void apply(Settlement settlement, SettlementRequest request) {
        settlement.setMontantPaye(request.montantPaye());
        settlement.setMontantRestant(request.montantRestant());
        settlement.setPayee(request.payee());
        settlement.setDateReglement(request.dateReglement());
        settlement.setFactureId(request.factureId());
    }

    private SettlementResponse toResponse(Settlement settlement) {
        return new SettlementResponse(
                settlement.getIdReglement(),
                settlement.getMontantPaye(),
                settlement.getMontantRestant(),
                settlement.getPayee(),
                settlement.getDateReglement(),
                settlement.getFactureId(),
                settlement.getStatus(),
                settlement.getReversedAt(),
                settlement.getReversalReason());
    }
}
