import { DatePipe, DecimalPipe, TitleCasePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../auth/auth-service';
import { Loan, LoanService, LoanStatus, errorMessage } from '../../loans/loan-service';
import { StatusChip } from '../../loans/status-chip/status-chip';

/** First page of the admin area: open a loan by its reference and see what the bank does for it. */
@Component({
  imports: [
    DatePipe,
    DecimalPipe,
    TitleCasePipe,
    ReactiveFormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    RouterLink,
    StatusChip,
  ],
  selector: 'app-admin-home',
  styleUrl: './admin-home.css',
  templateUrl: './admin-home.html',
})
export class AdminHome {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly loans = inject(LoanService);

  protected readonly user = this.auth.currentUser;
  protected readonly role = computed(() =>
    this.auth.role() === 'APPROVER' ? 'Approver' : 'Officer',
  );

  /** What each role works on first: an officer prepares the file, an approver decides. */
  protected readonly filters: { label: string; status?: LoanStatus }[] = [
    { label: 'All' },
    { label: 'To check', status: 'SUBMITTED' },
    { label: 'To score', status: 'DOCUMENTS_CHECKED' },
    { label: 'To approve', status: 'SCORED' },
    { label: 'To pay out', status: 'APPROVED' },
    { label: 'Overdue', status: 'REPAYING' },
  ];
  protected readonly selected = signal<LoanStatus | undefined>(undefined);
  protected readonly list = signal<Loan[]>([]);
  protected readonly loading = signal(true);
  protected readonly error = signal('');

  protected readonly form = inject(NonNullableFormBuilder).group({
    reference: ['', [Validators.required, Validators.pattern(/\S/)]],
  });

  protected readonly tasks = [
    {
      icon: 'folder_open',
      title: 'Documents',
      text: 'An officer checks that the documents are complete.',
    },
    {
      icon: 'speed',
      title: 'Scoring',
      text: 'An officer enters income, debt and history. High risk is rejected.',
    },
    {
      icon: 'verified_user',
      title: 'Approval',
      text: 'An approver decides. Above 10,000, two different approvers.',
    },
    {
      icon: 'payments',
      title: 'Disbursement',
      text: 'An officer or an approver pays out the money.',
    },
  ];

  constructor() {
    // Start with the loans this role works on first
    this.filter(this.auth.role() === 'APPROVER' ? 'SCORED' : 'SUBMITTED');
  }

  protected filter(status?: LoanStatus): void {
    this.selected.set(status);
    this.loading.set(true);
    this.error.set('');
    this.loans.list({ status }).subscribe({
      next: (loans) => {
        // Only a loan that is being paid back can be late, and only the late ones need attention
        this.list.set(status === 'REPAYING' ? loans.filter((l) => l.overduePayments) : loans);
        this.loading.set(false);
      },
      error: (e) => {
        this.list.set([]);
        this.error.set(errorMessage(e));
        this.loading.set(false);
      },
    });
  }

  protected approvals(loan: Loan): string {
    return `${loan.approvedBy?.length ?? 0} of ${loan.requiredApprovals ?? 1}`;
  }

  protected open(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.router.navigate(['/admin/loans', this.form.getRawValue().reference.trim()]);
  }
}
