import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { authInterceptor } from './auth.interceptor';
import { AuthService, expiresAt } from './auth.service';

/** A JWT-shaped token whose "exp" is the given number of seconds from now. */
function tokenExpiringIn(seconds: number): string {
  const payload = btoa(JSON.stringify({ exp: Math.floor(Date.now() / 1000) + seconds }));
  return `header.${payload}.signature`;
}

describe('authInterceptor', () => {
  let http: HttpClient;
  let backend: HttpTestingController;

  function logIn(accessToken: string): void {
    localStorage.setItem('querty.session', JSON.stringify({ email: 'a@b.c', accessToken, refreshToken: 'refresh-1' }));
  }

  function setUp(): void {
    TestBed.configureTestingModule({
      providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(withInterceptors([authInterceptor])), provideHttpClientTesting()]
    });
    http = TestBed.inject(HttpClient);
    backend = TestBed.inject(HttpTestingController);
  }

  afterEach(() => {
    backend.verify();
    localStorage.clear();
  });

  it('adds the access token to API calls', async () => {
    const token = tokenExpiringIn(600);
    logIn(token);
    setUp();
    http.get('/api/workspaces').subscribe();
    await Promise.resolve();
    expect(backend.expectOne('/api/workspaces').request.headers.get('Authorization')).toBe(`Bearer ${token}`);
  });

  it('does not add a token to login calls', () => {
    logIn(tokenExpiringIn(600));
    setUp();
    http.post('/api/auth/login', {}).subscribe();
    expect(backend.expectOne('/api/auth/login').request.headers.has('Authorization')).toBeFalse();
  });

  it('refreshes an expiring token once, then sends the new one', async () => {
    logIn(tokenExpiringIn(5));
    setUp();
    http.get('/api/workspaces').subscribe();
    http.get('/api/workspaces/1/documents').subscribe();
    await Promise.resolve();

    const refresh = backend.expectOne('/api/auth/refresh');
    expect(refresh.request.body).toEqual({ refreshToken: 'refresh-1' });
    const fresh = tokenExpiringIn(900);
    refresh.flush({ accessToken: fresh, refreshToken: 'refresh-2', tokenType: 'Bearer', expiresIn: 900 });
    await new Promise(resolve => setTimeout(resolve));

    expect(backend.expectOne('/api/workspaces').request.headers.get('Authorization')).toBe(`Bearer ${fresh}`);
    expect(backend.expectOne('/api/workspaces/1/documents').request.headers.get('Authorization')).toBe(`Bearer ${fresh}`);
    expect(TestBed.inject(AuthService).isLoggedIn()).toBeTrue();
  });

  it('logs out on 401', async () => {
    logIn(tokenExpiringIn(600));
    setUp();
    http.get('/api/workspaces').subscribe({ error: () => undefined });
    await Promise.resolve();
    backend.expectOne('/api/workspaces').flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(TestBed.inject(AuthService).isLoggedIn()).toBeFalse();
    expect(localStorage.getItem('querty.session')).toBeNull();
  });

});

describe('expiresAt', () => {
  it('reads expiry from the token, and treats an unreadable token as expired', () => {
    expect(expiresAt(tokenExpiringIn(60))).toBeGreaterThan(Date.now());
    expect(expiresAt('not-a-jwt')).toBe(0);
  });
});
