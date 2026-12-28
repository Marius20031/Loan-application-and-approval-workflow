import { ComponentFixture, TestBed } from '@angular/core/testing';
import { PayoutForm } from './payout-form';

describe('PayoutForm', () => {
  let fixture: ComponentFixture<PayoutForm>;
  const payOut = vi.fn();

  beforeEach(async () => {
    payOut.mockReset();
    fixture = TestBed.createComponent(PayoutForm);
    fixture.componentInstance.payOut.subscribe(payOut);
    await fixture.whenStable();
  });

  const page = () => fixture.nativeElement as HTMLElement;

  async function submit(rate: string, months: string) {
    page()
      .querySelectorAll('input')
      .forEach((input, i) => {
        input.value = [rate, months][i];
        input.dispatchEvent(new Event('input'));
      });
    page().querySelector('form')!.dispatchEvent(new Event('submit'));
    await fixture.whenStable();
  }

  it('emits the terms', async () => {
    page().querySelectorAll<HTMLButtonElement>('mat-button-toggle button')[1].click();

    await submit('7.5', '36');

    expect(payOut).toHaveBeenCalledWith({ method: 'fixed-principal', rate: 7.5, months: 36 });
  });

  it.each([
    ['', '', 2],
    ['101', '12', 1],
    ['10', '0', 1],
    ['10', '1.5', 1],
    ['10', '361', 1],
  ])('does not pay out with rate "%s" and months "%s"', async (rate, months, errors) => {
    await submit(rate, months);

    expect(payOut).not.toHaveBeenCalled();
    expect(page().querySelectorAll('mat-error').length).toBe(errors);
  });
});
