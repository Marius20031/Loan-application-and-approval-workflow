import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { DocumentService, fileProblem } from './document-service';

describe('DocumentService', () => {
  let service: DocumentService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(DocumentService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('sends the file with its document type', () => {
    const file = new File(['%PDF-'], 'id.pdf');
    service.upload('abc', 'IDENTITY_CARD', file).subscribe();

    const { request } = http.expectOne('/api/loans/abc/files?type=IDENTITY_CARD');
    expect(request.method).toBe('POST');
    expect((request.body as FormData).get('file')).toEqual(file);
  });

  it('accepts and rejects one file', () => {
    service.accept('abc', 'f1', '2030-05-01').subscribe();
    service.reject('abc', 'f1', 'Not readable').subscribe();

    expect(http.expectOne('/api/loans/abc/files/f1/accept').request.body).toEqual({
      expiryDate: '2030-05-01',
    });
    expect(http.expectOne('/api/loans/abc/files/f1/reject').request.body).toEqual({
      reason: 'Not readable',
    });
  });

  it.each([
    ['id.PDF', 10, null],
    ['photo.jpeg', 5 * 1024 * 1024, null],
    ['page.html', 10, 'Choose a PDF, PNG or JPG file.'],
    ['id.pdf', 0, 'This file is empty.'],
    ['id.pdf', 5 * 1024 * 1024 + 1, 'This file is larger than 5 MB.'],
  ])('checks %s with %i bytes', (name, size, problem) => {
    expect(fileProblem(new File([new Uint8Array(size)], name))).toBe(problem);
  });
});
