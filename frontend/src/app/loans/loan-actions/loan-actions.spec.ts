import { HttpErrorResponse } from '@angular/common/http';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { AuthService } from '../../auth/auth-service';
import { DocumentService } from '../document-service';
import { Loan, LoanService, LoanStatus } from '../loan-service';
import { LoanActions } from './loan-actions';

describe('LoanActions', () => {
  let fixture: ComponentFixture<LoanActions>;
  const api = {
    checkDocuments: vi.fn(),
    score: vi.fn(),
    approve: vi.fn(),
    reject: vi.fn(),
    disburse: vi.fn(),
  };
  const list = vi.fn();
  const changed = vi.fn();
  const role = signal('APPROVER');

  async function show(
    status: LoanStatus,
    approvedBy: string[] = [],
    loanType?: Loan['loanType'],
    profile?: Loan['profile'],
  ) {
    fixture = TestBed.createComponent(LoanActions);
    fixture.componentRef.setInput('loan', {
      id: 'abc',
      status,
      amount: 25000,
      approvedBy,
      loanType,
      profile,
    } satisfies Loan);
    fixture.componentInstance.changed.subscribe(changed);
    await fixture.whenStable();
  }

  beforeEach(async () => {
    Object.values(api).forEach((fn) => fn.mockReset());
    changed.mockReset();
    role.set('APPROVER');
    await TestBed.configureTestingModule({
      imports: [LoanActions],
      providers: [
        { provide: LoanService, useValue: api },
        { provide: DocumentService, useValue: { list, fileUrl: () => '/file' } },
        { provide: AuthService, useValue: { currentUser: signal('carol'), role } },
      ],
    }).compileComponents();
  });

  const page = () => fixture.nativeElement as HTMLElement;

  async function fill(values: string[]) {
    page()
      .querySelectorAll('input')
      .forEach((input, i) => {
        input.value = values[i];
        input.dispatchEvent(new Event('input'));
      });
    page().querySelector('form')!.dispatchEvent(new Event('submit'));
    await fixture.whenStable();
  }

  async function click() {
    page().querySelector<HTMLButtonElement>('button')!.click();
    await fixture.whenStable();
  }

  it('checks the documents of a submitted loan', async () => {
    role.set('OFFICER');
    api.checkDocuments.mockReturnValue(
      of({ id: 'abc', status: 'DOCUMENTS_CHECKED', amount: 25000 }),
    );
    await show('SUBMITTED');

    await click();

    expect(api.checkDocuments).toHaveBeenCalledWith('abc');
    expect(changed).toHaveBeenCalledWith(expect.objectContaining({ status: 'DOCUMENTS_CHECKED' }));
  });

  it.each<[string, boolean]>([
    ['PENDING', false],
    ['VERIFIED', true],
  ])('with a document that is %s, can finish the document check: %s', async (status, ready) => {
    role.set('OFFICER');
    list.mockReturnValue(of([{ type: 'TAX_RECORD', file: { id: 'f1', name: 'a.pdf', status } }]));

    await show('SUBMITTED', [], 'PERSONAL');

    expect(page().querySelector<HTMLButtonElement>('.complete')!.disabled).toBe(!ready);
    expect(page().querySelector('app-loan-documents .accept') !== null).toBe(!ready);
  });

  it('shows the documents to an approver without letting them decide', async () => {
    const file = { id: 'f1', name: 'a.pdf', status: 'PENDING' };
    list.mockReturnValue(of([{ type: 'TAX_RECORD', file }]));

    await show('SUBMITTED', [], 'PERSONAL');

    expect(page().querySelector('app-loan-documents a')).not.toBeNull();
    expect(page().querySelector('button')).toBeNull();
  });

  const FIGURES = { monthlyIncome: 5000, monthlyDebt: 500, yearsEmployed: 4, missedPayments: 0 };

  it('scores with the figures of the customer and passes the score and risk on to the page', async () => {
    role.set('OFFICER');
    api.score.mockReturnValue(of({ id: 'abc', status: 'SCORED', score: 720, risk: 'LOW' }));
    await show('DOCUMENTS_CHECKED', [], undefined, FIGURES);

    expect(page().querySelector('.figures')?.textContent).toContain('5,000');
    expect(page().querySelector('input')).toBeNull();
    click();

    // nothing is typed or sent: the backend uses what the customer gave
    expect(api.score).toHaveBeenCalledWith('abc');
    expect(changed).toHaveBeenCalledWith(
      expect.objectContaining({ amount: 25000, status: 'SCORED', score: 720, risk: 'LOW' }),
    );
  });

  it('does not offer scoring for a loan without the figures of the customer', async () => {
    role.set('OFFICER');
    await show('DOCUMENTS_CHECKED');

    expect(page().querySelector('button')).toBeNull();
    expect(page().querySelector('.info')?.textContent).toContain('no financial figures');
  });

  it('approves as the signed-in user, also when somebody else approved first', async () => {
    api.approve.mockReturnValue(of({ id: 'abc', status: 'APPROVED', amount: 25000 }));
    await show('SCORED', ['dan']);

    await click();

    expect(api.approve).toHaveBeenCalledWith('abc');
    expect(changed).toHaveBeenCalledWith(expect.objectContaining({ status: 'APPROVED' }));
  });

  it('asks for a second approver when the signed-in user already approved', async () => {
    await show('SCORED', ['carol']);

    expect(page().querySelector('.info')?.textContent).toContain('A second approver must sign in');
    // carol cannot approve twice
    expect(page().querySelector('button')).toBeNull();
  });

  it('rejects a loan only with a reason', async () => {
    api.reject.mockReturnValue(of({ id: 'abc', status: 'REJECTED', amount: 25000 }));
    await show('SCORED');
    page().querySelector<HTMLButtonElement>('.start-reject')!.click();
    await fixture.whenStable();
    const submit = async (reason: string) => {
      const field = page().querySelector('textarea')!;
      field.value = reason;
      field.dispatchEvent(new Event('input'));
      page().querySelector('form')!.dispatchEvent(new Event('submit'));
      await fixture.whenStable();
    };

    await submit('  ');
    expect(api.reject).not.toHaveBeenCalled();
    expect(page().querySelector('mat-error')?.textContent).toContain('Enter a reason');

    await submit(' Income could not be verified ');
    expect(api.reject).toHaveBeenCalledWith('abc', 'Income could not be verified');
    expect(changed).toHaveBeenCalledWith(expect.objectContaining({ status: 'REJECTED' }));
  });

  it('does not let an officer approve or reject', async () => {
    role.set('OFFICER');

    await show('SCORED');

    expect(page().querySelector('button')).toBeNull();
    expect(page().querySelector('.info')?.textContent).toContain('An approver has to sign in');
  });

  it.each<LoanStatus>(['SUBMITTED', 'DOCUMENTS_CHECKED'])(
    'leaves a loan that is %s to an officer when an approver opens it',
    async (status) => {
      await show(status);

      expect(page().querySelector('button')).toBeNull();
      expect(page().querySelector('.info')?.textContent).toContain(
        'An officer has to do this step',
      );
    },
  );

  it.each(['OFFICER', 'APPROVER'])('lets an %s pay out an approved loan', async (name) => {
    role.set(name);

    await show('APPROVED');

    expect(page().querySelector('button[type=submit]')?.textContent).toContain('Pay out loan');
  });

  it('shows why an approval was refused', async () => {
    api.approve.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 409,
            error: { error: 'carol has already approved this loan' },
          }),
      ),
    );
    await show('SCORED');

    await click();

    expect(page().querySelector('.error')?.textContent).toContain(
      'carol has already approved this loan',
    );
    expect(changed).not.toHaveBeenCalled();
  });

  it('pays out an approved loan with the terms', async () => {
    api.disburse.mockReturnValue(of({ id: 'abc', status: 'REPAYING', amount: 25000 }));
    await show('APPROVED');

    await fill(['10', '12']);

    expect(api.disburse).toHaveBeenCalledWith('abc', { method: 'annuity', rate: 10, months: 12 });
    expect(changed).toHaveBeenCalledWith(expect.objectContaining({ status: 'REPAYING' }));
  });

  it('has nothing left to do for a closed loan', async () => {
    await show('CLOSED');

    expect(page().textContent).toContain('The customer paid back the whole loan');
    expect(page().querySelector('button')).toBeNull();
  });
});
