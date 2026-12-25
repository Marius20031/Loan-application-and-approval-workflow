import { Component, input } from '@angular/core';
import { LoanStatus, STATUS_LABELS } from '../loan-service';

/** The status of a loan as a small coloured label. */
@Component({
  selector: 'app-status-chip',
  host: { class: 'status', '[attr.data-status]': 'status()' },
  styleUrl: './status-chip.css',
  template: '{{ labels[status()] }}',
})
export class StatusChip {
  readonly status = input.required<LoanStatus>();

  protected readonly labels = STATUS_LABELS;
}
