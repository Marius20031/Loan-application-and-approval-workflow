import { NonNullableFormBuilder, Validators } from '@angular/forms';
import { RepaymentMethod } from './loan-service';

/** Method, yearly rate and months, with the same limits as the backend. */
export function termsForm(fb: NonNullableFormBuilder, rate: number | null, months: number | null) {
  return fb.group({
    method: fb.control<RepaymentMethod>('annuity'),
    rate: fb.control<number | null>(rate, [
      Validators.required,
      Validators.min(0),
      Validators.max(100),
    ]),
    months: fb.control<number | null>(months, [
      Validators.required,
      Validators.min(1),
      Validators.max(360),
      Validators.pattern(/^\d+$/),
    ]),
  });
}
