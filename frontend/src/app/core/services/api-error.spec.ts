import { HttpErrorResponse } from '@angular/common/http';
import { apiError } from './api-error';

describe('apiError', () => {
  it('reads the backend message and field errors', () => {
    expect(apiError(new HttpErrorResponse({ status: 409, error: { message: 'Conflict!' } }))).toBe('Conflict!');
    expect(apiError(new HttpErrorResponse({ status: 400, error: { fieldErrors: { email: 'invalid' } } }))).toContain('email');
  });

  it('handles network errors and unknown values', () => {
    expect(apiError(new HttpErrorResponse({ status: 0 }))).toContain('injoignable');
    expect(apiError('x')).toBe('Erreur inattendue');
  });
});
