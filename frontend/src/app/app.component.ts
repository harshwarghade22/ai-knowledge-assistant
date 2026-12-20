import { Component, inject } from '@angular/core';
import { RouterLink, RouterOutlet } from '@angular/router';
import { AuthService } from './core/auth.service';

@Component({
  selector: 'app-root',
  imports: [RouterLink, RouterOutlet],
  template: `
    <header>
      <a routerLink="/workspaces" class="brand">Knowledge Assistant</a>
      @if (auth.isLoggedIn()) {
        <span class="muted">{{ auth.email() }}</span>
        <button type="button" class="link" (click)="auth.logout()">Log out</button>
      }
    </header>
    <main><router-outlet /></main>
  `
})
export class AppComponent {
  readonly auth = inject(AuthService);
}
