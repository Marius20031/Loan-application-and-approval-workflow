import { HttpErrorResponse } from '@angular/common/http';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { AuthService } from '../../auth/auth-service';
import { LoanService } from '../loan-service';
import { NewLoan } from './new-loan';

describe('NewLoan', () => {
  let fixture: ComponentFixture<NewLoan>;
  const create = vi.fn();

  beforeEach(async () => {
    create.mockReset();
    await TestBed.configureTestingModule({
      imports: [NewLoan],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { currentUser: signal('alice') } },
        { provide: LoanService, useValue: { create } },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(NewLoan);
    await fixture.whenStable();
  });

  const page = () => fixture.nativeElement as HTMLElement;
  const inputs = () => Array.from(page().querySelectorAll('input'));

  async function submit(amount: string, figures = ['5000', '500', '4', '0']) {
    // inputs: applicant, amount, then the four figures
    [amount, ...figures].forEach((value, i) => {
      const input = inputs()[i + 1];
      input.value = value;
      input.dispatchEvent(new Event('input'));
    });
    page().querySelector('form')!.dispatchEvent(new Event('submit'));
    await fixture.whenStable();
  }

  it('fills in the signed-in user as applicant', () => {
    expect(inputs()[0].value).toBe('alice');
  });

  it('does not submit without a positive amount', async () => {
    await submit('0');

    expect(create).not.toHaveBeenCalled();
    expect(page().querySelector('mat-error')?.textContent).toContain('greater than 0');
  });

  it('does not submit without the figures about the finances', async () => {
    await submit('25000', ['', '', '', '']);

    expect(create).not.toHaveBeenCalled();
    expect(page().querySelectorAll('mat-error').length).toBe(4);
  });

  it('submits the application and shows its reference', async () => {
    create.mockReturnValue(of({ id: 'abc-123', status: 'SUBMITTED', amount: 25000 }));

    await submit('25000');

    expect(create).toHaveBeenCalledWith(25000, 'PERSONAL', {
      monthlyIncome: 5000,
      monthlyDebt: 500,
      yearsEmployed: 4,
      missedPayments: 0,
    });
    expect(page().querySelector('.reference')?.textContent).toContain('abc-123');
    expect(page().querySelector('.status')?.textContent).toContain('Submitted');
    expect(page().querySelector<HTMLAnchorElement>('a.view')?.getAttribute('href')).toBe('/loans/abc-123');
  });

  it('sends the customer on to the documents when the backend keeps them', async () => {
    create.mockReturnValue(
      of({ id: 'abc-123', status: 'SUBMITTED', amount: 25000, loanType: 'MORTGAGE' }),
    );

    await submit('25000');

    expect(page().querySelector('.type')?.textContent).toBe('Mortgage');
    expect(page().querySelector('a.view')?.textContent).toContain('Add documents');
  });

  it('shows the error sent by the backend', async () => {
    create.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 400, error: { error: 'applicant and positive amount required' } })),
    );

    await submit('500');

    expect(page().querySelector('.error')?.textContent).toContain('applicant and positive amount required');
  });
});
