import { DecimalPipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, input } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { RouterLink } from '@angular/router';
import { catchError, of, throwError } from 'rxjs';
import { LoanActions } from '../loan-actions/loan-actions';
import { LoanDocuments } from '../loan-documents/loan-documents';
import { LoanHistory } from '../loan-history/loan-history';
import { LoanPayments } from '../loan-payments/loan-payments';
import { LoanReview } from '../loan-review/loan-review';
import { LOAN_TYPE_LABELS, LoanService, LoanStatus } from '../loan-service';
import { StatusChip } from '../status-chip/status-chip';

const STEPS = ['Submitted', 'Documents checked', 'Scored', 'Approved', 'Disbursed'];

// Index of the last step in STEPS that a loan with this status has completed
const REACHED: Record<LoanStatus, number> = {
  SUBMITTED: 0,
  DOCUMENTS_CHECKED: 1,
  SCORED: 2,
  APPROVED: 3,
  DISBURSED: 4,
  REPAYING: 4,
  CLOSED: 4,
  REJECTED: -1,
};

// What the customer reads under the step bar
const WHAT_NEXT: Record<LoanStatus, string> = {
  SUBMITTED: 'We received your application and are checking your documents.',
  DOCUMENTS_CHECKED: 'Your documents are complete. Next, we calculate your credit score.',
  SCORED: 'Your credit score is ready. The loan is waiting for approval.',
  APPROVED: 'Your loan is approved. The money will be paid out next.',
  DISBURSED: 'The money was paid out.',
  REPAYING: 'The money was paid out and the repayment period has started.',
  CLOSED: 'You paid back the whole loan. It is closed.',
  REJECTED: 'You can submit a new application at any time.',
};

// The backend only calculates a schedule for these. After the payout the real payments replace it.
const HAS_SCHEDULE: LoanStatus[] = ['APPROVED', 'DISBURSED', 'REPAYING'];

/**
 * One loan: amount, status and progress through the workflow.
 * Everybody sees when each step happened. Staff also see the score and the approvals,
 * and get the action for the current step.
 */
@Component({
  imports: [
    DecimalPipe,
    RouterLink,
    MatButtonModule,
    MatIconModule,
    LoanActions,
    LoanDocuments,
    LoanHistory,
    LoanPayments,
    LoanReview,
    StatusChip,
  ],
  selector: 'app-loan-details',
  styleUrl: './loan-details.css',
  templateUrl: './loan-details.html',
})
export class LoanDetails {
  private readonly loans = inject(LoanService);

  /** Loan id from the URL (/loans/:id or /admin/loans/:id). */
  readonly id = input.required<string>();
  /** Set by the route, see app.routes.ts. */
  readonly admin = input(false);

  // null means the backend has no loan with this id
  protected readonly loan = rxResource({
    params: () => this.id(),
    stream: ({ params: id }) =>
      this.loans
        .get(id)
        .pipe(
          catchError((e: HttpErrorResponse) => (e.status === 404 ? of(null) : throwError(() => e))),
        ),
  });
  protected readonly steps = STEPS;
  protected readonly typeLabels = LOAN_TYPE_LABELS;
  protected readonly whatNext = WHAT_NEXT;
  protected readonly hasSchedule = HAS_SCHEDULE;

  protected stepState(index: number, status: LoanStatus): 'done' | 'next' | 'todo' {
    const reached = REACHED[status];
    if (index <= reached) {
      return 'done';
    }
    return index === reached + 1 ? 'next' : 'todo';
  }
}
