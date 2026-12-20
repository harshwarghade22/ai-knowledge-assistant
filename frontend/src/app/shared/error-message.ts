import { HttpErrorResponse } from '@angular/common/http';

/** A readable message from a failed call, using the backend's {code, message, details} body when present. */
export function errorMessage(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 0) {
      return 'Could not reach the server. Is the backend running?';
    }
    const body = error.error;
    if (body?.details && Object.keys(body.details).length > 0) {
      return Object.entries(body.details).map(([field, problem]) => `${field}: ${problem}`).join('; ');
    }
    return body?.message ?? `Request failed (${error.status})`;
  }
  return 'Something went wrong. Please try again.';
}
