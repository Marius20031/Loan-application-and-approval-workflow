import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { Loan, LoanService, Payment, PaymentStatus } from '../loan-service';
import { LoanPayments } from './loan-payments';

const loan: Loan = {
  id: 'abc',
  amount: 12000,
  status: 'REPAYING',
  terms: { method: 'annuity', rate: 10, months: 3 },
};
const payment = (number: number, status: PaymentStatus): Payment => ({
  number,
  status,
  dueDate: `2027-0${number}-28`,
  payment: 1054.99,
  principal: 954.99,
  interest: 100,
  remainingBalance: 11045.01,
  paidAt: status === 'PAID' ? '2027-01-27T10:15:00Z' : null,
});

describe('LoanPayments', () => {
  let fixture: ComponentFixture<LoanPayments>;
  const payments = vi.fn();
  const pay = vi.fn();
  const changed = vi.fn();

  beforeEach(() => {
    [payments, pay, changed].forEach((fn) => fn.mockReset());
    TestBed.configureTestingModule({
      imports: [LoanPayments],
      providers: [{ provide: LoanService, useValue: { payments, pay } }],
    });
  });

  async function show(list: Payment[], canPay = true) {
    payments.mockReturnValue(of(list));
    fixture = TestBed.createComponent(LoanPayments);
    fixture.componentRef.setInput('loan', loan);
    fixture.componentRef.setInput('canPay', canPay);
    fixture.componentInstance.changed.subscribe(changed);
    await fixture.whenStable();
  }

  const page = () => fixture.nativeElement as HTMLElement;
  const states = () =>
    Array.from(page().querySelectorAll('.state')).map((s) => s.textContent?.trim());

  async function click() {
    page().querySelector<HTMLButtonElement>('.next button')!.click();
    await fixture.whenStable();
  }

  it('lists the payments and points out the late one', async () => {
    await show([payment(1, 'PAID'), payment(2, 'OVERDUE'), payment(3, 'OPEN')]);

    expect(payments).toHaveBeenCalledWith('abc');
    expect(page().textContent).toContain('Equal payments at 10% a year. 1 of 3 paid.');
    expect(states()).toEqual(['Paid 27 Jan 2027', 'Overdue', 'Open']);
    expect(page().querySelector('.next.late')?.textContent).toContain('was due 28 Feb 2027');
    expect(page().querySelector('.next button')?.textContent).toContain('Pay month 2');
  });

  it('pays the next month and loads the payments again', async () => {
    await show([payment(1, 'OPEN'), payment(2, 'OPEN')]);
    pay.mockReturnValue(of(loan));
    payments.mockReturnValue(of([payment(1, 'PAID'), payment(2, 'OPEN')]));

    await click();

    expect(pay).toHaveBeenCalledWith('abc', 1);
    expect(changed).toHaveBeenCalledWith(loan);
    expect(states()).toEqual(['Paid 27 Jan 2027', 'Open']);
  });

  it('shows why a payment was refused', async () => {
    await show([payment(1, 'OPEN')]);
    const error = { error: 'month 1 is already paid' };
    pay.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 409, error })));

    await click();

    expect(page().querySelector('[role="alert"]')?.textContent).toContain('already paid');
    expect(changed).not.toHaveBeenCalled();
    expect(payments).toHaveBeenCalledTimes(2);
  });

  it('does not let staff pay', async () => {
    await show([payment(1, 'OPEN')], false);

    expect(page().querySelector('.next')).not.toBeNull();
    expect(page().querySelector('.next button')).toBeNull();
  });

  it('has nothing left to pay after the last month', async () => {
    await show([payment(1, 'PAID'), payment(2, 'PAID')]);

    expect(page().querySelector('.next')).toBeNull();
  });
});
