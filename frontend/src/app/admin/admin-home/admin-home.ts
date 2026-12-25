import { Component, computed, inject } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { Router } from '@angular/router';
import { AuthService } from '../../auth/auth-service';

/** First page of the admin area: open a loan by its reference and see what the bank does for it. */
@Component({
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
  ],
  selector: 'app-admin-home',
  styleUrl: './admin-home.css',
  templateUrl: './admin-home.html',
})
export class AdminHome {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected readonly user = this.auth.currentUser;
  protected readonly role = computed(() =>
    this.auth.role() === 'APPROVER' ? 'Approver' : 'Officer',
  );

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

  protected open(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.router.navigate(['/admin/loans', this.form.getRawValue().reference.trim()]);
  }
}
