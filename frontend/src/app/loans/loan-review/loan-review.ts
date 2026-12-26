import { DatePipe, TitleCasePipe } from '@angular/common';
import { Component, input } from '@angular/core';
import { Loan } from '../loan-service';

/** For staff: who applied, the credit score and who already approved. */
@Component({
  imports: [DatePipe, TitleCasePipe],
  selector: 'app-loan-review',
  styleUrl: './loan-review.css',
  templateUrl: './loan-review.html',
})
export class LoanReview {
  readonly loan = input.required<Loan>();
}
