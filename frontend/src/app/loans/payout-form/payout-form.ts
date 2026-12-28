import { Component, inject, input, output } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { LoanTerms, METHOD_LABELS } from '../loan-service';
import { termsForm } from '../terms-form';

/** For staff: how the customer pays the loan back. Emits the terms when the loan is paid out. */
@Component({
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatButtonToggleModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
  ],
  selector: 'app-payout-form',
  styleUrl: './payout-form.css',
  templateUrl: './payout-form.html',
})
export class PayoutForm {
  readonly busy = input(false);
  readonly payOut = output<LoanTerms>();

  protected readonly form = termsForm(inject(NonNullableFormBuilder), null, null);
  protected readonly labels = METHOD_LABELS;

  protected submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.payOut.emit(this.form.getRawValue() as LoanTerms);
  }
}
