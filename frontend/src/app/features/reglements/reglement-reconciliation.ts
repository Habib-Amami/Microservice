import { DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButton } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatDatepickerModule } from '@angular/material/datepicker';
import { MatFormFieldModule } from '@angular/material/form-field';
import { Subject, switchMap } from 'rxjs';
import { loadState } from '../../core/api/load-state';
import { ReglementService } from '../../core/services/reglement.service';
import { toIsoDate } from '../../shared/utils/date';
import { Loader } from '../../shared/components/loader';

/**
 * Reporting card: invoiced vs settled, outstanding, recovery and the active /
 * reversed settlement counts for a date range. Defaults to the demo seed year
 * so the pristine dataset renders immediately.
 */
@Component({
  selector: 'app-reglement-reconciliation',
  imports: [
    ReactiveFormsModule,
    DecimalPipe,
    MatCardModule,
    MatButton,
    MatDatepickerModule,
    MatFormFieldModule,
    Loader,
  ],
  template: `
    <mat-card appearance="outlined">
      <mat-card-header>
        <mat-card-title>Reconciliation</mat-card-title>
      </mat-card-header>
      <mat-card-content>
        <form [formGroup]="form" (ngSubmit)="submit()" class="range-form">
          <mat-form-field subscriptSizing="dynamic">
            <mat-label>Period</mat-label>
            <mat-date-range-input [rangePicker]="picker">
              <input matStartDate formControlName="start" placeholder="Start date" />
              <input matEndDate formControlName="end" placeholder="End date" />
            </mat-date-range-input>
            <mat-datepicker-toggle matIconSuffix [for]="picker" />
            <mat-date-range-picker #picker />
          </mat-form-field>
          <button mat-flat-button type="submit" [disabled]="form.invalid">Compute</button>
        </form>
        @if (result(); as state) {
          @if (state.loading) {
            <app-loader />
          } @else if (state.error) {
            <p class="error">{{ state.error }}</p>
          } @else if (state.data; as report) {
            <div class="metrics">
              <div>
                <span class="label">Invoiced</span>
                <span class="metric">{{ report.invoiceTotal | number: '1.2-2' }}</span>
              </div>
              <div>
                <span class="label">Settled</span>
                <span class="metric">{{ report.settledTotal | number: '1.2-2' }}</span>
              </div>
              <div>
                <span class="label">Outstanding</span>
                <span class="metric">{{ report.outstandingTotal | number: '1.2-2' }}</span>
              </div>
              <div>
                <span class="label">Recovery</span>
                <span class="metric">{{ report.recoveryRate | number: '1.0-2' }} %</span>
              </div>
              <div>
                <span class="label">Active</span>
                <span class="metric">{{ report.activeSettlements }}</span>
              </div>
              <div>
                <span class="label">Reversed</span>
                <span class="metric">{{ report.reversedSettlements }}</span>
              </div>
            </div>
          }
        }
      </mat-card-content>
    </mat-card>
  `,
  styles: `
    .range-form {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 12px;
      margin-top: 8px;
    }
    .metrics {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(140px, 1fr));
      gap: 16px;
      margin-top: 16px;
    }
    .metrics div {
      display: flex;
      flex-direction: column;
      gap: 4px;
    }
    .label {
      color: var(--mat-sys-on-surface-variant);
      font: var(--mat-sys-label-medium);
    }
    .metric {
      font: var(--mat-sys-headline-small);
    }
    .error {
      color: var(--mat-sys-error);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export default class ReglementReconciliation {
  private readonly api = inject(ReglementService);

  protected readonly form = inject(FormBuilder).group({
    start: [new Date(2025, 0, 1) as Date | null, Validators.required],
    end: [new Date(2025, 11, 31) as Date | null, Validators.required],
  });

  private readonly submissions = new Subject<{ start: Date; end: Date }>();

  protected readonly result = toSignal(
    this.submissions.pipe(
      switchMap(({ start, end }) =>
        loadState(this.api.reconciliation(toIsoDate(start), toIsoDate(end))),
      ),
    ),
    { initialValue: null },
  );

  constructor() {
    this.submit();
  }

  protected submit(): void {
    const { start, end } = this.form.getRawValue();
    if (start && end) {
      this.submissions.next({ start, end });
    }
  }
}
