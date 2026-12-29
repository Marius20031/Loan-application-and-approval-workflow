import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { LoanService, errorMessage } from './loan-service';

describe('LoanService', () => {
  let service: LoanService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(LoanService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('creates a loan', () => {
    service.create(25000, 'MORTGAGE', { monthlyIncome: 5000, monthlyDebt: 500, yearsEmployed: 4, missedPayments: 0 }).subscribe();

    const req = http.expectOne('/api/loans');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({
      amount: 25000,
      loanType: 'MORTGAGE',
      monthlyIncome: 5000,
      monthlyDebt: 500,
      yearsEmployed: 4,
      missedPayments: 0,
    });
    req.flush({ id: 'abc', status: 'SUBMITTED', amount: 25000 });
  });

  it('lists the loans with and without filters', () => {
    service.list().subscribe();
    const all = http.expectOne((r) => r.url === '/api/loans' && r.method === 'GET');
    expect(all.request.params.keys()).toEqual([]);
    all.flush([]);

    service.list({ status: 'SCORED', applicant: 'alice' }).subscribe();
    const some = http.expectOne((r) => r.url === '/api/loans' && r.method === 'GET');
    expect(some.request.params.get('status')).toBe('SCORED');
    expect(some.request.params.get('applicant')).toBe('alice');
    some.flush([]);
  });

  it('reads a loan by id', () => {
    service.get('abc').subscribe();

    expect(http.expectOne('/api/loans/abc').request.method).toBe('GET');
  });

  it('posts each workflow step to its own endpoint', () => {
    service.checkDocuments('abc').subscribe();
    service.score('abc', { monthlyIncome: 5000, monthlyDebt: 500, yearsEmployed: 4, missedPayments: 0 }).subscribe();
    service.approve('abc').subscribe();
    service.disburse('abc', { method: 'annuity', rate: 10, months: 12 }).subscribe();

    expect(http.expectOne('/api/loans/abc/documents').request.method).toBe('POST');
    expect(http.expectOne('/api/loans/abc/score').request.body).toEqual({
      monthlyIncome: 5000,
      monthlyDebt: 500,
      yearsEmployed: 4,
      missedPayments: 0,
    });
    expect(http.expectOne('/api/loans/abc/approve').request.body).toEqual({});
    expect(http.expectOne('/api/loans/abc/disburse').request.body).toEqual({
      method: 'annuity',
      rate: 10,
      months: 12,
    });
  });

  it('asks for the history of a loan', () => {
    service.history('abc').subscribe();

    expect(http.expectOne('/api/loans/abc/history').request.method).toBe('GET');
  });

  it('asks for the payments and pays one month', () => {
    service.payments('abc').subscribe();
    expect(http.expectOne('/api/loans/abc/payments').request.method).toBe('GET');

    service.pay('abc', 2).subscribe();
    const req = http.expectOne('/api/loans/abc/payments').request;
    expect(req.method).toBe('POST');
    expect(req.body).toEqual({ number: 2 });
  });

  it('rejects a loan with the reason', () => {
    service.reject('abc', 'Income could not be verified').subscribe();

    const req = http.expectOne('/api/loans/abc/reject').request;
    expect(req.method).toBe('POST');
    expect(req.body).toEqual({ reason: 'Income could not be verified' });
  });

  it('asks for the repayment schedule with method, rate and months', () => {
    service.schedule('abc', 'fixed-principal', 12, 24).subscribe();

    const req = http.expectOne((r) => r.url === '/api/loans/abc/schedule');
    expect(req.request.params.get('method')).toBe('fixed-principal');
    expect(req.request.params.get('rate')).toBe('12');
    expect(req.request.params.get('months')).toBe('24');
  });
});

describe('errorMessage', () => {
  it('uses the message sent by the backend', () => {
    const e = new HttpErrorResponse({ status: 409, error: { error: 'Cannot move loan from SUBMITTED to APPROVED' } });
    expect(errorMessage(e)).toBe('Cannot move loan from SUBMITTED to APPROVED');
  });

  it('explains when the server cannot be reached', () => {
    expect(errorMessage(new HttpErrorResponse({ status: 0 }))).toContain('Could not reach the server');
  });

  it('falls back to a generic message', () => {
    expect(errorMessage(new HttpErrorResponse({ status: 500 }))).toContain('Something went wrong');
  });
});
