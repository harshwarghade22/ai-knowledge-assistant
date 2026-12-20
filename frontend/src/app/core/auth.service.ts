import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { TokenResponse } from './api.models';

interface Session {
  email: string;
  accessToken: string;
  refreshToken: string;
}

const STORAGE_KEY = 'querty.session';
/** Refresh a little before expiry, so a request never leaves with a token that dies in flight. */
const REFRESH_MARGIN_MS = 30_000;

/**
 * Login state and tokens. Access tokens last 15 minutes; {@link accessToken} refreshes them
 * automatically with the 7-day refresh token, so users only log in again after a week away.
 */
// shortcut: tokens live in localStorage, readable by any script on the page; move the refresh token to an HttpOnly cookie before handling real users
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);

  private readonly session = signal<Session | null>(load());
  private refreshing: Promise<string> | null = null;

  readonly isLoggedIn = computed(() => this.session() !== null);
  readonly email = computed(() => this.session()?.email ?? '');

  async login(email: string, password: string): Promise<void> {
    const tokens = await firstValueFrom(
      this.http.post<TokenResponse>('/api/auth/login', { email, password }));
    this.save({ email: email.trim().toLowerCase(), accessToken: tokens.accessToken, refreshToken: tokens.refreshToken });
  }

  async register(email: string, password: string): Promise<void> {
    await firstValueFrom(this.http.post('/api/auth/register', { email, password }));
    await this.login(email, password);
  }

  logout(): void {
    this.save(null);
    void this.router.navigate(['/login']);
  }

  /** A valid access token, refreshed first if it is about to expire; null when logged out. */
  async accessToken(): Promise<string | null> {
    const current = this.session();
    if (!current) {
      return null;
    }
    if (expiresAt(current.accessToken) - Date.now() > REFRESH_MARGIN_MS) {
      return current.accessToken;
    }
    // Several requests may notice at once; they share one refresh call
    this.refreshing ??= this.refresh(current).finally(() => (this.refreshing = null));
    return this.refreshing;
  }

  private async refresh(current: Session): Promise<string> {
    try {
      const tokens = await firstValueFrom(
        this.http.post<TokenResponse>('/api/auth/refresh', { refreshToken: current.refreshToken }));
      this.save({ ...current, accessToken: tokens.accessToken, refreshToken: tokens.refreshToken });
      return tokens.accessToken;
    } catch (error) {
      this.logout();
      throw error;
    }
  }

  private save(session: Session | null): void {
    this.session.set(session);
    if (session) {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(session));
    } else {
      localStorage.removeItem(STORAGE_KEY);
    }
  }
}

function load(): Session | null {
  try {
    return JSON.parse(localStorage.getItem(STORAGE_KEY) ?? 'null') as Session | null;
  } catch {
    return null;
  }
}

/** Expiry time (ms) from the JWT's "exp" claim; 0 if it can't be read, which forces a refresh. */
export function expiresAt(jwt: string): number {
  try {
    const payload = JSON.parse(atob(jwt.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')));
    return typeof payload.exp === 'number' ? payload.exp * 1000 : 0;
  } catch {
    return 0;
  }
}
