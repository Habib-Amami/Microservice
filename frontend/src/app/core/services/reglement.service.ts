import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { Reconciliation, Reglement } from '../models/reglement.model';

/**
 * `POST`/`PUT /reglements` are not exposed in the UI: the backend requires a
 * `facture` and validates amounts against the invoice balance. Deletes are soft
 * reversals (`REVERSED`), so reversed rows are only listed on request.
 */
@Injectable({ providedIn: 'root' })
export class ReglementService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/reglements`;

  list(includeReversed = false): Observable<Reglement[]> {
    return this.http.get<Reglement[]>(this.baseUrl, {
      params: includeReversed ? { includeReversed: true } : {},
    });
  }

  get(id: number): Observable<Reglement> {
    return this.http.get<Reglement>(`${this.baseUrl}/${id}`);
  }

  /** Soft reversal: the row is kept with status `REVERSED`. */
  reverse(id: number): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/${id}`);
  }

  listByFacture(factureId: number, includeReversed = false): Observable<Reglement[]> {
    return this.http.get<Reglement[]>(`${this.baseUrl}/facture/${factureId}`, {
      params: includeReversed ? { includeReversed: true } : {},
    });
  }

  /** Dates are `yyyy-MM-dd`. */
  revenue(startDate: string, endDate: string): Observable<number> {
    return this.http.get<number>(`${this.baseUrl}/revenue`, {
      params: { startDate, endDate },
    });
  }

  reconciliation(startDate: string, endDate: string): Observable<Reconciliation> {
    return this.http.get<Reconciliation>(`${this.baseUrl}/reconciliation`, {
      params: { startDate, endDate },
    });
  }
}
