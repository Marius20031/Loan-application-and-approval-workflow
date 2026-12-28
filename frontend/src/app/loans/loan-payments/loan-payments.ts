import { DatePipe, DecimalPipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, input, output, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { finalize } from 'rxjs';
import { Loan, LoanService, METHOD_LABELS, Payment, errorMessage } from '../loan-service';

/** The monthly payments of a loan that was paid out. Customers can pay the next one. */
@Component({
  imports: [DatePipe, DecimalPipe, MatButtonModule, MatIconModule],
  selector: 'app-loan-payments',
  styleUrl: './loan-payments.css',
  templateUrl: './loan-payments.html',
})
export class LoanPayments {
  private readonly service = inject(LoanService);

  readonly loan = input.required<Loan>();
  readonly canPay = input(false);
  /** Emits the loan after a payment. The last payment closes it. */
  readonly changed = output<Loan>();

  protected readonly payments = rxResource({
    params: () => this.loan().id,
    stream: ({ params: id }) => this.service.payments(id),
  });
  protected readonly list = computed(() => (this.payments.hasValue() ? this.payments.value() : []));
  protected readonly paid = computed(() => this.list().filter((p) => p.status === 'PAID').length);
  /** Payments are made in order, so this is the only one that can be paid now. */
  protected readonly next = computed(() => this.list().find((p) => p.status !== 'PAID'));

  protected readonly paying = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly labels = METHOD_LABELS;

  protected pay(payment: Payment): void {
    this.paying.set(true);
    this.error.set(null);
    this.service
      .pay(this.loan().id, payment.number)
      .pipe(
        finalize(() => {
          this.paying.set(false);
          // Also after an error: the payment may already be made in another tab
          this.payments.reload();
        }),
      )
      .subscribe({
        next: (loan) => this.changed.emit(loan),
        error: (e: HttpErrorResponse) => this.error.set(errorMessage(e)),
      });
  }
}
