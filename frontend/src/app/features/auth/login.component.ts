import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { errorMessage } from '../../shared/error-message';

@Component({
  selector: 'app-login',
  imports: [FormsModule],
  template: `
    <form class="card narrow" (ngSubmit)="submit()">
      <h1>{{ registering() ? 'Create an account' : 'Log in' }}</h1>
      <label>Email <input name="email" type="email" [(ngModel)]="email" required autocomplete="email"></label>
      <label>Password
        <input name="password" type="password" [(ngModel)]="password" required minlength="8"
               [autocomplete]="registering() ? 'new-password' : 'current-password'">
      </label>
      @if (error()) {<p class="error" role="alert">{{ error() }}</p>}
      <button type="submit" [disabled]="busy()">{{ registering() ? 'Register' : 'Log in' }}</button>
      <button type="button" class="link" (click)="registering.set(!registering()); error.set('')">
        {{ registering() ? 'I already have an account' : 'Create an account' }}
      </button>
    </form>
  `
})
export class LoginComponent {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  email = '';
  password = '';
  readonly registering = signal(false);
  readonly busy = signal(false);
  readonly error = signal('');

  async submit(): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    try {
      if (this.registering()) {
        await this.auth.register(this.email, this.password);
      } else {
        await this.auth.login(this.email, this.password);
      }
      await this.router.navigate(['/workspaces']);
    } catch (e) {
      this.error.set(errorMessage(e));
    } finally {
      this.busy.set(false);
    }
  }
}
