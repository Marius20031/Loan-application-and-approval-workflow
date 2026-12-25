import { Component, computed, inject } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { AuthService } from '../../auth/auth-service';

/** First page of the admin area: who is signed in and what the bank does for each loan. */
@Component({
  imports: [MatIconModule],
  selector: 'app-admin-home',
  styleUrl: './admin-home.css',
  templateUrl: './admin-home.html',
})
export class AdminHome {
  private readonly auth = inject(AuthService);

  protected readonly user = this.auth.currentUser;
  protected readonly role = computed(() =>
    this.auth.role() === 'APPROVER' ? 'Approver' : 'Officer',
  );

  protected readonly tasks = [
    { icon: 'folder_open', title: 'Documents', text: 'Check that the documents are complete.' },
    {
      icon: 'speed',
      title: 'Scoring',
      text: 'Enter income, debt and history. High risk is rejected.',
    },
    { icon: 'verified_user', title: 'Approval', text: 'Two different approvers above 10,000.' },
    { icon: 'payments', title: 'Disbursement', text: 'Pay out the money and start the repayment.' },
  ];
}
