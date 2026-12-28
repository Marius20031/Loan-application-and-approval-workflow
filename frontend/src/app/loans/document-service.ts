import { HttpClient } from '@angular/common/http';
import { Service, inject } from '@angular/core';
import { Observable } from 'rxjs';

export type DocumentType =
  | 'IDENTITY_CARD'
  | 'PROOF_OF_INCOME'
  | 'PROPERTY_DEED'
  | 'TAX_RECORD'
  | 'FINANCIAL_STATEMENT'
  | 'COLLATERAL_PROOF'
  | 'OTHER';

export type DocumentStatus = 'PENDING' | 'VERIFIED' | 'REJECTED' | 'EXPIRED';

/** One document that a loan needs, with the file the customer added for it. */
export interface LoanDocument {
  type: DocumentType;
  file: DocumentFile | null;
}

export interface DocumentFile {
  /** Every upload gets a new id, so an officer never accepts a file they did not see. */
  id: string;
  name: string;
  status: DocumentStatus;
  uploadedAt: string;
  /** A date without a time, for example 2030-05-01. */
  expiryDate: string | null;
  rejectionReason: string | null;
}

export const DOCUMENT_LABELS: Record<DocumentType, string> = {
  IDENTITY_CARD: 'Identity card',
  PROOF_OF_INCOME: 'Proof of income',
  PROPERTY_DEED: 'Property deed',
  TAX_RECORD: 'Tax record',
  FINANCIAL_STATEMENT: 'Financial statement',
  COLLATERAL_PROOF: 'Proof of collateral',
  OTHER: 'Other document',
};

export const DOCUMENT_STATUS_LABELS: Record<DocumentStatus, string> = {
  PENDING: 'Waiting for check',
  VERIFIED: 'Accepted',
  REJECTED: 'Rejected',
  EXPIRED: 'Expired',
};

const MAX_BYTES = 5 * 1024 * 1024;

/** What is wrong with a file before it is sent, or null. The backend checks it again. */
export function fileProblem(file: File): string | null {
  if (!/\.(pdf|png|jpe?g)$/i.test(file.name)) {
    return 'Choose a PDF, PNG or JPG file.';
  }
  if (file.size === 0) {
    return 'This file is empty.';
  }
  return file.size > MAX_BYTES ? 'This file is larger than 5 MB.' : null;
}

/** The documents of a loan. Every change returns the whole list again. */
@Service()
export class DocumentService {
  private readonly http = inject(HttpClient);

  list(loanId: string): Observable<LoanDocument[]> {
    return this.http.get<LoanDocument[]>(this.url(loanId));
  }

  /** Adds the file for one document, or replaces the one that is there. */
  upload(loanId: string, type: DocumentType, file: File): Observable<LoanDocument[]> {
    const body = new FormData();
    body.append('file', file);
    return this.http.post<LoanDocument[]>(this.url(loanId), body, { params: { type } });
  }

  accept(loanId: string, fileId: string, expiryDate: string | null): Observable<LoanDocument[]> {
    return this.http.post<LoanDocument[]>(`${this.fileUrl(loanId, fileId)}/accept`, { expiryDate });
  }

  reject(loanId: string, fileId: string, reason: string): Observable<LoanDocument[]> {
    return this.http.post<LoanDocument[]>(`${this.fileUrl(loanId, fileId)}/reject`, { reason });
  }

  /** The address of the file itself, for a link. */
  fileUrl(loanId: string, fileId: string): string {
    return `${this.url(loanId)}/${encodeURIComponent(fileId)}`;
  }

  private url(loanId: string): string {
    return `/api/loans/${encodeURIComponent(loanId)}/files`;
  }
}
