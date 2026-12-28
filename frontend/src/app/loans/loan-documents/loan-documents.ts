import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, input, linkedSignal, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import {
  AbstractControl,
  NonNullableFormBuilder,
  ReactiveFormsModule,
  Validators,
} from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { Observable, finalize } from 'rxjs';
import {
  DOCUMENT_LABELS,
  DOCUMENT_STATUS_LABELS,
  DocumentFile,
  DocumentService,
  DocumentType,
  LoanDocument,
  fileProblem,
} from '../document-service';
import { Loan, errorMessage } from '../loan-service';

const notInThePast = ({ value }: AbstractControl<string>) =>
  value && value < new Date().toISOString().slice(0, 10) ? { past: true } : null;

/** The documents a loan needs. Customers add the files, officers accept or reject them. */
@Component({
  imports: [
    DatePipe,
    ReactiveFormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
  ],
  selector: 'app-loan-documents',
  styleUrl: './loan-documents.css',
  templateUrl: './loan-documents.html',
})
export class LoanDocuments {
  private readonly service = inject(DocumentService);
  private readonly fb = inject(NonNullableFormBuilder);

  readonly loan = input.required<Loan>();
  readonly canUpload = input(false);
  readonly canReview = input(false);

  protected readonly documents = rxResource({
    // The whole loan and not only its id, so "Refresh status" loads the documents again too
    params: () => this.loan(),
    stream: ({ params: loan }) => this.service.list(loan.id),
  });
  /** Stays on the page while the documents are loaded again. */
  protected readonly list = linkedSignal<LoanDocument[] | undefined, LoanDocument[]>({
    source: () => (this.documents.hasValue() ? this.documents.value() : undefined),
    computation: (loaded, previous) => loaded ?? previous?.value ?? [],
  });
  /** True once every document is accepted. */
  readonly complete = computed(
    () => this.list().length > 0 && this.list().every((d) => d.file?.status === 'VERIFIED'),
  );

  /** The document that is being changed now. */
  protected readonly saving = signal<DocumentType | null>(null);
  protected readonly error = signal<{ type: DocumentType; text: string } | null>(null);
  /** The form that is open under a document. */
  protected readonly open = signal<{ fileId: string; form: 'accept' | 'reject' } | null>(null);
  protected readonly labels = DOCUMENT_LABELS;
  protected readonly statusLabels = DOCUMENT_STATUS_LABELS;

  protected readonly acceptForm = this.fb.group({
    expiryDate: ['', [Validators.required, notInThePast]],
  });
  protected readonly rejectForm = this.fb.group({
    reason: ['', [Validators.required, Validators.pattern(/\S/)]],
  });

  protected url(file: DocumentFile): string {
    return this.service.fileUrl(this.loan().id, file.id);
  }

  protected upload(type: DocumentType, picker: HTMLInputElement): void {
    const file = picker.files?.[0];
    // Without this, choosing the same file again would not count as a change
    picker.value = '';
    if (!file) {
      return;
    }
    const problem = fileProblem(file);
    if (problem) {
      this.error.set({ type, text: problem });
      return;
    }
    this.run(type, this.service.upload(this.loan().id, type, file));
  }

  /** An identity card runs out, so the officer first enters until when it is valid. */
  protected startAccept(type: DocumentType, file: DocumentFile): void {
    if (type === 'IDENTITY_CARD') {
      this.acceptForm.reset();
      this.open.set({ fileId: file.id, form: 'accept' });
    } else {
      this.run(type, this.service.accept(this.loan().id, file.id, null));
    }
  }

  protected startReject(file: DocumentFile): void {
    this.rejectForm.reset();
    this.open.set({ fileId: file.id, form: 'reject' });
  }

  protected accept(type: DocumentType, file: DocumentFile): void {
    if (this.acceptForm.invalid) {
      this.acceptForm.markAllAsTouched();
      return;
    }
    const { expiryDate } = this.acceptForm.getRawValue();
    this.run(type, this.service.accept(this.loan().id, file.id, expiryDate));
  }

  protected reject(type: DocumentType, file: DocumentFile): void {
    if (this.rejectForm.invalid) {
      this.rejectForm.markAllAsTouched();
      return;
    }
    const reason = this.rejectForm.getRawValue().reason.trim();
    this.run(type, this.service.reject(this.loan().id, file.id, reason));
  }

  private run(type: DocumentType, request: Observable<LoanDocument[]>): void {
    this.saving.set(type);
    this.error.set(null);
    request.pipe(finalize(() => this.saving.set(null))).subscribe({
      next: (documents) => {
        this.open.set(null);
        this.documents.set(documents);
      },
      error: (e: HttpErrorResponse) => {
        this.error.set({ type, text: errorMessage(e) });
        // The file may be replaced or checked by somebody else in the meantime
        this.documents.reload();
      },
    });
  }
}
