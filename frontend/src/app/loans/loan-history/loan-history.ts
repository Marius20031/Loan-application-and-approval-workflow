import { DatePipe } from '@angular/common';
import { Component, computed, inject, input } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { Loan, LoanService, STATUS_LABELS } from '../loan-service';

/** When each step of a loan happened, oldest first. */
@Component({
  imports: [DatePipe],
  selector: 'app-loan-history',
  styleUrl: './loan-history.css',
  templateUrl: './loan-history.html',
})
export class LoanHistory {
  private readonly service = inject(LoanService);

  readonly loan = input.required<Loan>();

  // The status is part of the request, so the history loads again after every step
  protected readonly history = rxResource({
    params: () => ({ id: this.loan().id, status: this.loan().status }),
    stream: ({ params }) => this.service.history(params.id),
  });

  protected readonly entries = computed(() => {
    const changes = this.history.hasValue() ? this.history.value() : [];
    // Submitting is not a status change, so it comes from the loan. The sample loans do have it.
    return changes.some((change) => change.to === 'SUBMITTED')
      ? changes
      : [{ to: 'SUBMITTED' as const, at: this.loan().createdAt }, ...changes];
  });
  protected readonly labels = STATUS_LABELS;
}
