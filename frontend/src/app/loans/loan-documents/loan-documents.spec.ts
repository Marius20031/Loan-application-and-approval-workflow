import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { DocumentFile, DocumentService, DocumentType, LoanDocument } from '../document-service';
import { Loan } from '../loan-service';
import { LoanDocuments } from './loan-documents';

const loan: Loan = { id: 'abc', amount: 5000, status: 'SUBMITTED', loanType: 'PERSONAL' };
const missing = (type: DocumentType): LoanDocument => ({ type, file: null });
const added = (type: DocumentType, more: Partial<DocumentFile> = {}): LoanDocument => ({
  type,
  file: {
    id: `file-${type}`,
    name: 'scan.pdf',
    status: 'PENDING',
    uploadedAt: '2026-12-28T10:00:00Z',
    expiryDate: null,
    rejectionReason: null,
    ...more,
  },
});

describe('LoanDocuments', () => {
  let fixture: ComponentFixture<LoanDocuments>;
  const api = { list: vi.fn(), upload: vi.fn(), accept: vi.fn(), reject: vi.fn() };
  const fileUrl = (loanId: string, fileId: string) => `/api/loans/${loanId}/files/${fileId}`;

  beforeEach(() => {
    Object.values(api).forEach((fn) => fn.mockReset());
    TestBed.configureTestingModule({
      imports: [LoanDocuments],
      providers: [{ provide: DocumentService, useValue: { ...api, fileUrl } }],
    });
  });

  async function show(
    list: LoanDocument[],
    can: { canUpload?: boolean; canReview?: boolean } = {},
  ) {
    api.list.mockReturnValue(of(list));
    fixture = TestBed.createComponent(LoanDocuments);
    fixture.componentRef.setInput('loan', loan);
    fixture.componentRef.setInput('canUpload', can.canUpload ?? false);
    fixture.componentRef.setInput('canReview', can.canReview ?? false);
    await fixture.whenStable();
  }

  const page = () => fixture.nativeElement as HTMLElement;
  const states = () =>
    Array.from(page().querySelectorAll('.state')).map((s) => s.textContent?.trim());
  const alert = () => page().querySelector('[role="alert"]')?.textContent;

  async function click(selector: string) {
    page().querySelector<HTMLElement>(selector)!.click();
    await fixture.whenStable();
  }

  async function choose(file: File) {
    const picker = page().querySelector<HTMLInputElement>('input[type=file]')!;
    Object.defineProperty(picker, 'files', { value: [file], configurable: true });
    picker.dispatchEvent(new Event('change'));
    await fixture.whenStable();
  }

  async function submit(value: string) {
    const field = page().querySelector<HTMLInputElement>('form input')!;
    field.value = value;
    field.dispatchEvent(new Event('input'));
    page().querySelector('form')!.dispatchEvent(new Event('submit'));
    await fixture.whenStable();
  }

  it('shows what is needed and what was added', async () => {
    await show([
      added('IDENTITY_CARD', { status: 'VERIFIED', expiryDate: '2030-05-01' }),
      added('TAX_RECORD', { status: 'REJECTED', rejectionReason: 'Page 2 is missing' }),
      missing('PROPERTY_DEED'),
    ]);

    expect(api.list).toHaveBeenCalledWith('abc');
    expect(states()).toEqual(['Accepted', 'Rejected', 'Not added yet']);
    expect(page().querySelector('li')?.textContent).toContain('valid until 1 May 2030');
    expect(page().querySelector('.reason')?.textContent).toBe('Reason: Page 2 is missing');
    expect(page().querySelector('a')?.getAttribute('href')).toBe(
      '/api/loans/abc/files/file-IDENTITY_CARD',
    );
    // Without a right to change something there is nothing to press
    expect(page().querySelector('button, input')).toBeNull();
  });

  it('lets the customer add a file and shows it', async () => {
    await show([missing('IDENTITY_CARD')], { canUpload: true });
    api.upload.mockReturnValue(of([added('IDENTITY_CARD')]));
    const file = new File(['%PDF-'], 'id.pdf');

    await choose(file);

    expect(api.upload).toHaveBeenCalledWith('abc', 'IDENTITY_CARD', file);
    expect(states()).toEqual(['Waiting for check']);
    expect(page().querySelector('button')?.textContent).toContain('Replace file');
  });

  it('does not send a file of the wrong kind', async () => {
    await show([missing('IDENTITY_CARD')], { canUpload: true });

    await choose(new File(['<p>'], 'page.html'));

    expect(api.upload).not.toHaveBeenCalled();
    expect(alert()).toContain('Choose a PDF, PNG or JPG file.');
  });

  it('does not let the customer replace an accepted file', async () => {
    await show([added('TAX_RECORD', { status: 'VERIFIED' })], { canUpload: true });

    expect(page().querySelector('button')).toBeNull();
  });

  it('asks until when an identity card is valid', async () => {
    await show([added('IDENTITY_CARD')], { canReview: true });
    api.accept.mockReturnValue(of([added('IDENTITY_CARD', { status: 'VERIFIED' })]));
    await click('.accept');

    await submit('2020-01-01');
    expect(api.accept).not.toHaveBeenCalled();
    expect(page().querySelector('mat-error')?.textContent).toContain('not in the past');

    await submit('2099-05-01');
    expect(api.accept).toHaveBeenCalledWith('abc', 'file-IDENTITY_CARD', '2099-05-01');
    expect(states()).toEqual(['Accepted']);
    expect(page().querySelector('form')).toBeNull();
    expect(fixture.componentInstance.complete()).toBe(true);
  });

  it('accepts any other document right away', async () => {
    await show([added('TAX_RECORD'), missing('PROPERTY_DEED')], { canReview: true });
    const accepted = added('TAX_RECORD', { status: 'VERIFIED' });
    api.accept.mockReturnValue(of([accepted, missing('PROPERTY_DEED')]));

    await click('.accept');

    expect(api.accept).toHaveBeenCalledWith('abc', 'file-TAX_RECORD', null);
    expect(states()).toEqual(['Accepted', 'Not added yet']);
    expect(fixture.componentInstance.complete()).toBe(false);
  });

  it('rejects a document only with a reason', async () => {
    await show([added('TAX_RECORD')], { canReview: true });
    api.reject.mockReturnValue(of([added('TAX_RECORD', { status: 'REJECTED' })]));
    await click('.start-reject');

    await submit('  ');
    expect(api.reject).not.toHaveBeenCalled();

    await submit(' Not readable ');
    expect(api.reject).toHaveBeenCalledWith('abc', 'file-TAX_RECORD', 'Not readable');
    expect(states()).toEqual(['Rejected']);
  });

  it('loads the documents again when a step was refused', async () => {
    await show([added('TAX_RECORD')], { canReview: true });
    const error = { error: 'The customer replaced this file.' };
    api.accept.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 404, error })));
    api.list.mockReturnValue(of([added('TAX_RECORD', { id: 'new', name: 'better.pdf' })]));

    await click('.accept');

    expect(alert()).toContain('The customer replaced this file.');
    expect(page().querySelector('a')?.textContent).toBe('better.pdf');
  });

  it('loads the documents again with a fresh loan', async () => {
    await show([added('TAX_RECORD')], { canUpload: true });
    api.list.mockReturnValue(of([added('TAX_RECORD', { status: 'VERIFIED' })]));

    fixture.componentRef.setInput('loan', { ...loan });
    await fixture.whenStable();

    expect(states()).toEqual(['Accepted']);
  });

  it('says so when the documents cannot be loaded', async () => {
    api.list.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 500 })));
    fixture = TestBed.createComponent(LoanDocuments);
    fixture.componentRef.setInput('loan', loan);
    await fixture.whenStable();

    expect(alert()).toContain('Could not load the documents.');
    expect(fixture.componentInstance.complete()).toBe(false);
  });
});
