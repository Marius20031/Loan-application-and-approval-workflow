import { DecimalPipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { RouterLink } from '@angular/router';
import { Subscription, finalize } from 'rxjs';
import { Installment, LoanService, RepaymentMethod, errorMessage } from '../loan-service';

interface Plan {
  method: RepaymentMethod;
  rate: number;
  months: number;
  installments: Installment[];
}

/** What the customer pays back every month, for a repayment method, interest rate and period. */
@Component({
  imports: [
    DecimalPipe,
    ReactiveFormsModule,
    RouterLink,
    MatButtonModule,
    MatButtonToggleModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
  ],
  selector: 'app-repayment-schedule',
  styleUrl: './repayment-schedule.css',
  templateUrl: './repayment-schedule.html',
})
export class RepaymentSchedule implements OnInit {
  private readonly loans = inject(LoanService);
  private readonly fb = inject(NonNullableFormBuilder);
  private request?: Subscription;

  /** Loan id from the URL (/loans/:id/schedule). */
  readonly id = input.required<string>();

  protected readonly form = this.fb.group({
    method: this.fb.control<RepaymentMethod>('annuity'),
    rate: this.fb.control<number | null>(12, [
      Validators.required,
      Validators.min(0),
      Validators.max(100),
    ]),
    months: this.fb.control<number | null>(24, [
      Validators.required,
      Validators.min(1),
      Validators.max(360),
      Validators.pattern(/^\d+$/),
    ]),
  });
  protected readonly loading = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly plan = signal<Plan | null>(null);

  protected readonly summary = computed(() => {
    const installments = this.plan()?.installments ?? [];
    return {
      first: installments.at(0)?.payment ?? 0,
      last: installments.at(-1)?.payment ?? 0,
      interest: sum(installments.map((i) => i.interest)),
      total: sum(installments.map((i) => i.payment)),
    };
  });

  ngOnInit(): void {
    this.calculate();
  }

  protected calculate(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const { method, rate, months } = this.form.getRawValue();
    // Switching the method quickly must not let an older answer win
    this.request?.unsubscribe();
    this.loading.set(true);
    this.error.set(null);
    this.request = this.loans
      .schedule(this.id(), method, rate!, months!)
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: (installments) =>
          this.plan.set({ method, rate: rate!, months: months!, installments }),
        error: (e: HttpErrorResponse) => {
          this.plan.set(null);
          this.error.set(errorMessage(e));
        },
      });
  }
}

/** Adds amounts in cents, because 0.1 + 0.2 is not exactly 0.3 in JavaScript. */
function sum(amounts: number[]): number {
  return amounts.reduce((cents, amount) => cents + Math.round(amount * 100), 0) / 100;
}
