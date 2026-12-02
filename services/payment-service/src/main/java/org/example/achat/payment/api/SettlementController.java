package org.example.achat.payment.api;

import jakarta.validation.Valid;
import org.example.achat.payment.api.dto.ReconciliationResponse;
import org.example.achat.payment.api.dto.SettlementRequest;
import org.example.achat.payment.api.dto.SettlementResponse;
import org.example.achat.payment.application.SettlementApplicationService;
import org.example.achat.payment.application.SettlementWriteResult;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/reglements")
public class SettlementController {

    private final SettlementApplicationService service;

    public SettlementController(SettlementApplicationService service) {
        this.service = service;
    }

    @GetMapping
    public List<SettlementResponse> findAll(
            @RequestParam(defaultValue = "false") boolean includeReversed) {
        return service.findAll(includeReversed);
    }

    @GetMapping("/{reglementId}")
    public SettlementResponse findById(@PathVariable Long reglementId) {
        return service.findById(reglementId);
    }

    @PostMapping
    public ResponseEntity<SettlementResponse> create(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody SettlementRequest request) {
        SettlementWriteResult result = service.create(request, idempotencyKey);
        return ResponseEntity
                .status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(result.settlement());
    }

    @PutMapping("/{reglementId}")
    public SettlementResponse update(
            @PathVariable Long reglementId,
            @Valid @RequestBody SettlementRequest request) {
        return service.update(reglementId, request);
    }

    @DeleteMapping("/{reglementId}")
    public ResponseEntity<Void> delete(@PathVariable Long reglementId) {
        service.reverse(reglementId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/facture/{factureId}")
    public List<SettlementResponse> findByInvoice(
            @PathVariable Long factureId,
            @RequestParam(defaultValue = "false") boolean includeReversed) {
        return service.findByInvoice(factureId, includeReversed);
    }

    @GetMapping("/revenue")
    public float revenue(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return service.getRevenue(startDate, endDate);
    }

    /** Public reporting view for the UI; the same data is exposed internally for services. */
    @GetMapping("/reconciliation")
    public ReconciliationResponse reconciliation(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return service.getReconciliation(startDate, endDate);
    }
}
