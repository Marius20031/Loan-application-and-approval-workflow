import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { Installment, LoanService } from '../loan-service';
import { RepaymentSchedule } from './repayment-schedule';

// The backend's answer for 9,000 at 12% over 3 months
const ANNUITY: Installment[] = [
  { number: 1, payment: 3060.2, principal: 2970.2, interest: 90, remainingBalance: 6029.8 },
  { number: 2, payment: 3060.2, principal: 2999.9, interest: 60.3, remainingBalance: 3029.9 },
  { number: 3, payment: 3060.2, principal: 3029.9, interest: 30.3, remainingBalance: 0 },
];
const FIXED: Installment[] = [
  { number: 1, payment: 3090, principal: 3000, interest: 90, remainingBalance: 6000 },
  { number: 2, payment: 3060, principal: 3000, interest: 60, remainingBalance: 3000 },
  { number: 3, payment: 3030, principal: 3000, interest: 30, remainingBalance: 0 },
];

describe('RepaymentSchedule', () => {
  let fixture: ComponentFixture<RepaymentSchedule>;
  const schedule = vi.fn();

  async function open() {
    fixture = TestBed.createComponent(RepaymentSchedule);
    fixture.componentRef.setInput('id', 'abc');
    await fixture.whenStable();
  }

  beforeEach(async () => {
    schedule.mockReset();
    schedule.mockReturnValue(of(ANNUITY));
    await TestBed.configureTestingModule({
      imports: [RepaymentSchedule],
      providers: [provideRouter([]), { provide: LoanService, useValue: { schedule } }],
    }).compileComponents();
  });

  const page = () => fixture.nativeElement as HTMLElement;
  const text = (selector: string) => page().querySelector(selector)?.textContent ?? '';

  async function calculate(rate: string, months: string) {
    page()
      .querySelectorAll('input')
      .forEach((input, i) => {
        input.value = [rate, months][i];
        input.dispatchEvent(new Event('input'));
      });
    page().querySelector('form')!.dispatchEvent(new Event('submit'));
    await fixture.whenStable();
  }

  it('shows every installment for the default terms', async () => {
    await open();

    expect(schedule).toHaveBeenCalledWith('abc', 'annuity', 12, 24);
    expect(page().querySelectorAll('tbody tr').length).toBe(3);
    expect(text('tbody tr')).toContain('3,060.20');
    expect(text('tbody tr:last-child td:last-child')).toBe('0.00');
  });

  it('calculates again with another rate and period', async () => {
    await open();

    await calculate('7.5', '3');

    expect(schedule).toHaveBeenLastCalledWith('abc', 'annuity', 7.5, 3);
    expect(text('caption')).toContain('7.5% a year');
  });

  it('calculates again as soon as the method changes', async () => {
    await open();
    schedule.mockReturnValue(of(FIXED));

    page().querySelectorAll<HTMLButtonElement>('mat-button-toggle button')[1].click();
    await fixture.whenStable();

    expect(schedule).toHaveBeenLastCalledWith('abc', 'fixed-principal', 12, 24);
    expect(text('caption')).toContain('Decreasing payments');
  });

  it('adds up the interest and the total', async () => {
    await open();

    expect(text('.summary')).toContain('Monthly payment');
    expect(text('.summary')).toContain('180.60');
    expect(text('.summary')).toContain('9,180.60');
  });

  it('shows the first and the last payment when payments decrease', async () => {
    schedule.mockReturnValue(of(FIXED));
    await open();

    page().querySelectorAll<HTMLButtonElement>('mat-button-toggle button')[1].click();
    await fixture.whenStable();

    expect(text('.summary')).toContain('First payment');
    expect(text('.summary')).toContain('down to 3,030.00');
  });

  it.each([
    ['-1', '24'],
    ['12', '0'],
    ['12', '2.5'],
  ])('does not ask the backend for rate %s and %s months', async (rate, months) => {
    await open();
    schedule.mockClear();

    await calculate(rate, months);

    expect(schedule).not.toHaveBeenCalled();
    expect(page().querySelectorAll('mat-error').length).toBe(1);
  });

  it('explains when the loan has no schedule yet', async () => {
    schedule.mockReturnValue(
      throwError(
        () => new HttpErrorResponse({ status: 409, error: { error: 'Loan is not approved yet' } }),
      ),
    );

    await open();

    expect(text('.error')).toContain('Loan is not approved yet');
    expect(page().querySelector('table')).toBeNull();
  });
});
