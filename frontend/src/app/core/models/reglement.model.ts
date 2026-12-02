/** `ReglementResponse` */
export type ReglementStatus = 'ACTIVE' | 'REVERSED';

export interface Reglement {
  idReglement: number;
  montantPaye: number;
  montantRestant: number;
  payee: boolean;
  dateReglement: string;
  factureId: number | null;
  status: ReglementStatus;
  reversedAt: string | null;
  reversalReason: string | null;
}

/** `ReconciliationResponse` from payment-service. */
export interface Reconciliation {
  startDate: string;
  endDate: string;
  invoiceTotal: number;
  settledTotal: number;
  outstandingTotal: number;
  recoveryRate: number;
  activeSettlements: number;
  reversedSettlements: number;
}
