import { HttpErrorResponse } from '@angular/common/http';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { AuthService } from '../../auth/auth-service';
import { DocumentService } from '../document-service';
import { Loan, LoanService, LoanStatus } from '../loan-service';
import { LoanDetails } from './loan-details';

describe('LoanDetails', () => {
  let fixture: ComponentFixture<LoanDetails>;
  const get = vi.fn();
  const payments = () =>
    of([{ number: 1, status: 'OPEN', dueDate: '2027-01-28', payment: 100, remainingBalance: 0 }]);

  const list = () => of([{ type: 'TAX_RECORD', file: null }]);

  async function open(id: string, admin = false) {
    fixture = TestBed.createComponent(LoanDetails);
    fixture.componentRef.setInput('id', id);
    fixture.componentRef.setInput('admin', admin);
    await fixture.whenStable();
  }

  beforeEach(async () => {
    get.mockReset();
    await TestBed.configureTestingModule({
      imports: [LoanDetails],
      providers: [
        provideRouter([]),
        { provide: LoanService, useValue: { get, history: () => of([]), payments } },
        { provide: DocumentService, useValue: { list } },
        {
          provide: AuthService,
          useValue: { currentUser: signal('carol'), role: signal('APPROVER') },
        },
      ],
    }).compileComponents();
  });

  const page = () => fixture.nativeElement as HTMLElement;
  const stepClasses = () =>
    Array.from(page().querySelectorAll('.steps li')).map((li) => li.className);

  it('shows the amount, the status and how far the loan got', async () => {
    get.mockReturnValue(of<Loan>({ id: 'abc', status: 'DOCUMENTS_CHECKED', amount: 25000 }));

    await open('abc');

    expect(get).toHaveBeenCalledWith('abc');
    expect(page().querySelector('h1')?.textContent).toContain('25,000');
    expect(page().querySelector('.status')?.textContent).toContain('Documents checked');
    expect(stepClasses()).toEqual(['done', 'done', 'next', 'todo', 'todo']);
    expect(page().querySelector('app-loan-history')).not.toBeNull();
  });

  it('marks every step done once the loan is repaying', async () => {
    get.mockReturnValue(of<Loan>({ id: 'abc', status: 'REPAYING', amount: 5000 }));

    await open('abc');

    expect(stepClasses()).toEqual(['done', 'done', 'done', 'done', 'done']);
  });

  it('shows the score, the approvals and the actions to staff only', async () => {
    get.mockReturnValue(of<Loan>({ id: 'abc', status: 'SUBMITTED', amount: 5000 }));

    await open('abc', true);
    expect(page().querySelector('app-loan-review')).not.toBeNull();
    expect(page().querySelector('app-loan-actions')).not.toBeNull();
    expect(page().querySelector('.next-up')).toBeNull();

    await open('abc');
    expect(page().querySelector('app-loan-review')).toBeNull();
    expect(page().querySelector('app-loan-actions')).toBeNull();
    expect(page().querySelector('.next-up')?.textContent).toContain('checking your documents');
  });

  it('lets the customer refresh the status', async () => {
    get.mockReturnValueOnce(of<Loan>({ id: 'abc', status: 'SCORED', amount: 5000 }));
    get.mockReturnValueOnce(of<Loan>({ id: 'abc', status: 'APPROVED', amount: 5000 }));
    await open('abc');

    page().querySelector<HTMLButtonElement>('.next-up button')!.click();
    await fixture.whenStable();

    expect(page().querySelector('.status')?.textContent).toContain('Approved');
  });

  it.each<[LoanStatus, boolean]>([
    ['SCORED', false],
    ['APPROVED', true],
    ['REPAYING', true],
  ])('for a loan that is %s, links to the repayment schedule: %s', async (status, linked) => {
    get.mockReturnValue(of<Loan>({ id: 'abc', status, amount: 5000 }));

    await open('abc');

    const link = page().querySelector('a.schedule')?.getAttribute('href') ?? null;
    expect(link).toBe(linked ? '/loans/abc/schedule' : null);
  });

  it('shows the payments instead of the calculator once the terms are fixed', async () => {
    const terms = { method: 'annuity', rate: 10, months: 1 } as const;
    get.mockReturnValue(of<Loan>({ id: 'abc', status: 'REPAYING', amount: 5000, terms }));

    await open('abc');
    expect(page().querySelector('a.schedule')).toBeNull();
    expect(page().querySelector('app-loan-payments button')?.textContent).toContain('Pay month 1');

    await open('abc', true);
    expect(page().querySelector('app-loan-payments')).not.toBeNull();
    expect(page().querySelector('app-loan-payments button')).toBeNull();
  });

  it('lets the customer add documents until they are checked', async () => {
    const loan: Loan = { id: 'abc', status: 'SUBMITTED', amount: 5000, loanType: 'MORTGAGE' };
    get.mockReturnValue(of(loan));
    await open('abc');
    expect(page().querySelector('.label')?.textContent).toBe('Mortgage');
    expect(page().querySelector('.documents button')?.textContent).toContain('Add file');

    get.mockReturnValue(of<Loan>({ ...loan, status: 'SCORED' }));
    await open('abc');
    expect(page().querySelector('.documents li')).not.toBeNull();
    expect(page().querySelector('.documents button')).toBeNull();
  });

  it('shows the documents to staff once, inside the document check', async () => {
    get.mockReturnValue(
      of<Loan>({ id: 'abc', status: 'SUBMITTED', amount: 5000, loanType: 'PERSONAL' }),
    );

    await open('abc', true);

    expect(page().querySelectorAll('app-loan-documents').length).toBe(1);
    expect(page().querySelector('app-loan-actions app-loan-documents')).not.toBeNull();
  });

  it('has no documents while the backend does not keep them', async () => {
    get.mockReturnValue(of<Loan>({ id: 'abc', status: 'SUBMITTED', amount: 5000 }));

    await open('abc');

    expect(page().querySelector('.label')?.textContent).toBe('Loan amount');
    expect(page().querySelector('app-loan-documents')).toBeNull();
  });

  it.each<[string, Partial<Loan>, string | undefined]>([
    ['by an approver', { rejectionReason: 'Income too low' }, 'Reason: Income too low'],
    ['by its score', { risk: 'HIGH' }, 'Reason: the credit score shows a high risk.'],
    ['without a saved reason', {}, undefined],
  ])('tells the customer why a loan was rejected %s', async (_, more, reason) => {
    get.mockReturnValue(of<Loan>({ id: 'abc', status: 'REJECTED', amount: 5000, ...more }));

    await open('abc');

    expect(page().querySelector('.rejected')?.textContent).toContain('This loan was rejected');
    expect(page().querySelector('.reason')?.textContent).toBe(reason);
    expect(page().querySelector('.steps')).toBeNull();
  });

  it('shows who rejected a loan to staff only', async () => {
    get.mockReturnValue(
      of<Loan>({
        id: 'abc',
        status: 'REJECTED',
        amount: 5000,
        rejectionReason: 'Income too low',
        rejectedBy: 'dan',
      }),
    );

    await open('abc', true);
    expect(page().querySelector('.rejected-by')?.textContent).toBe('Rejected by dan');

    await open('abc');
    expect(page().querySelector('.rejected-by')).toBeNull();
  });

  it('says so when no loan has this reference', async () => {
    get.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 404 })));

    await open('missing');

    expect(page().querySelector('.not-found h1')?.textContent).toContain('Loan not found');
    expect(page().querySelector('.back')?.getAttribute('href')).toBe('/');
    expect(page().querySelector('.not-found a')).not.toBeNull();
  });

  it('sends staff back to the admin area and does not offer them a new application', async () => {
    get.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 404 })));

    await open('missing', true);

    expect(page().querySelector('.back')?.getAttribute('href')).toBe('/admin');
    expect(page().querySelector('.not-found a')).toBeNull();
  });
});
