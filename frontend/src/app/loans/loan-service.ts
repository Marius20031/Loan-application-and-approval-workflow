import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Service, inject } from '@angular/core';
import { Observable } from 'rxjs';

export type LoanStatus =
  | 'SUBMITTED'
  | 'DOCUMENTS_CHECKED'
  | 'SCORED'
  | 'APPROVED'
  | 'DISBURSED'
  | 'REPAYING'
  | 'CLOSED'
  | 'REJECTED';

export type LoanType = 'PERSONAL' | 'AUTO' | 'MORTGAGE' | 'BUSINESS';
export type RiskLevel = 'LOW' | 'MEDIUM' | 'HIGH';
export type RepaymentMethod = 'annuity' | 'fixed-principal';

export interface Loan {
  id: string;
  status: LoanStatus;
  amount: number;
  /** The fields below come with the list of loans and with every loan the backend returns. */
  applicant?: string;
  createdAt?: string;
  score?: number | null;
  risk?: RiskLevel | null;
  approvedBy?: string[];
  requiredApprovals?: number;
  /** What the approver wrote. A loan rejected by its score has none. */
  rejectionReason?: string | null;
  rejectedBy?: string | null;
  /** Set at the payout. Loans that were paid out before the terms were saved have none. */
  terms?: LoanTerms | null;
  /** Comes with every loan once the backend keeps documents. It decides which ones are needed. */
  loanType?: LoanType;
  /** How many payments are late. */
  overduePayments?: number;
  /** The figures the customer gave about their finances. */
  profile?: CreditProfile | null;
}

/** How a loan is paid back. The rate is in percent per year. */
export interface LoanTerms {
  method: RepaymentMethod;
  rate: number;
  months: number;
}

/** One status change of a loan. */
export interface HistoryEntry {
  from: LoanStatus;
  to: LoanStatus;
  at: string;
}

export interface CreditProfile {
  monthlyIncome: number;
  monthlyDebt: number;
  yearsEmployed: number;
  missedPayments: number;
}

export interface ScoreResult {
  id: string;
  status: LoanStatus;
  score: number;
  risk: RiskLevel;
}

export interface Installment {
  number: number;
  payment: number;
  principal: number;
  interest: number;
  remainingBalance: number;
}

export type PaymentStatus = 'PAID' | 'OVERDUE' | 'OPEN';

/** One month of a loan that was paid out. */
export interface Payment extends Installment {
  /** A date without a time, for example 2027-01-28. */
  dueDate: string;
  status: PaymentStatus;
  paidAt: string | null;
}

export const LOAN_TYPE_LABELS: Record<LoanType, string> = {
  PERSONAL: 'Personal loan',
  AUTO: 'Car loan',
  MORTGAGE: 'Mortgage',
  BUSINESS: 'Business loan',
};

export const METHOD_LABELS: Record<RepaymentMethod, string> = {
  annuity: 'Equal payments',
  'fixed-principal': 'Decreasing payments',
};

export const STATUS_LABELS: Record<LoanStatus, string> = {
  SUBMITTED: 'Submitted',
  DOCUMENTS_CHECKED: 'Documents checked',
  SCORED: 'Scored',
  APPROVED: 'Approved',
  DISBURSED: 'Disbursed',
  REPAYING: 'Repaying',
  CLOSED: 'Closed',
  REJECTED: 'Rejected',
};

/** The backend answers 400/409 with `{ error: "..." }`; show that text when there is one. */
export function errorMessage(e: HttpErrorResponse): string {
  if (e.status === 0) {
    return 'Could not reach the server. Please try again.';
  }
  return e.error?.error ?? 'Something went wrong. Please try again.';
}

/** Calls the loan endpoints of the backend, one method per step of the workflow. */
@Service()
export class LoanService {
  private readonly http = inject(HttpClient);

  /** The applicant is the signed-in user; the backend takes it from the session. */
  create(amount: number, loanType: LoanType, profile: CreditProfile): Observable<Loan> {
    return this.http.post<Loan>('/api/loans', { amount, loanType, ...profile });
  }

  /** The loans, newest first. Both filters are optional. */
  list(filters: { status?: LoanStatus; applicant?: string } = {}): Observable<Loan[]> {
    const params: Record<string, string> = {};
    if (filters.status) {
      params['status'] = filters.status;
    }
    if (filters.applicant) {
      params['applicant'] = filters.applicant;
    }
    return this.http.get<Loan[]>('/api/loans', { params });
  }

  get(id: string): Observable<Loan> {
    return this.http.get<Loan>(this.url(id));
  }

  /** The status changes, oldest first. */
  history(id: string): Observable<HistoryEntry[]> {
    return this.http.get<HistoryEntry[]>(this.url(id, 'history'));
  }

  checkDocuments(id: string): Observable<Loan> {
    return this.http.post<Loan>(this.url(id, 'documents'), {});
  }

  /** Without figures the backend scores with the ones the customer gave. */
  score(id: string, profile?: CreditProfile): Observable<ScoreResult> {
    return this.http.post<ScoreResult>(this.url(id, 'score'), profile ?? null);
  }

  /** The approver is the signed-in user; the backend takes it from the session. */
  approve(id: string): Observable<Loan> {
    return this.http.post<Loan>(this.url(id, 'approve'), {});
  }

  reject(id: string, reason: string): Observable<Loan> {
    return this.http.post<Loan>(this.url(id, 'reject'), { reason });
  }

  /** Pays out the money and fixes how it is paid back. */
  disburse(id: string, terms: LoanTerms): Observable<Loan> {
    return this.http.post<Loan>(this.url(id, 'disburse'), terms);
  }

  /** Every month of a loan that was paid out, in order. */
  payments(id: string): Observable<Payment[]> {
    return this.http.get<Payment[]>(this.url(id, 'payments'));
  }

  /** Pays one month. The number makes sure that a double click does not pay two. */
  pay(id: string, number: number): Observable<Loan> {
    return this.http.post<Loan>(this.url(id, 'payments'), { number });
  }

  schedule(id: string, method: RepaymentMethod, rate: number, months: number): Observable<Installment[]> {
    return this.http.get<Installment[]>(this.url(id, 'schedule'), {
      params: { method, rate, months },
    });
  }

  private url(id: string, action?: string): string {
    const base = `/api/loans/${encodeURIComponent(id)}`;
    return action ? `${base}/${action}` : base;
  }
}
