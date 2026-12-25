import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../auth/auth-service';
import { LoanService } from '../loan-service';
import { StatusChip } from '../status-chip/status-chip';

// How many loans are shown before "Show all"
const FIRST = 5;

/** The loans of the signed-in customer, newest first. */
@Component({
  imports: [DatePipe, DecimalPipe, RouterLink, MatButtonModule, MatIconModule, StatusChip],
  selector: 'app-my-loans',
  styleUrl: './my-loans.css',
  templateUrl: './my-loans.html',
})
export class MyLoans {
  private readonly service = inject(LoanService);
  private readonly user = inject(AuthService).currentUser;

  // Without a user nothing is requested: a list without an applicant would be everybody's loans
  protected readonly loans = rxResource({
    params: () => this.user() || undefined,
    stream: ({ params: applicant }) => this.service.list({ applicant }),
  });

  protected readonly showAll = signal(false);
  protected readonly visible = computed(() => {
    const all = this.loans.hasValue() ? this.loans.value() : [];
    return this.showAll() ? all : all.slice(0, FIRST);
  });
}
