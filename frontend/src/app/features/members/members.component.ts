import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Member, Role } from '../../core/api.models';
import { ApiService } from '../../core/api.service';
import { errorMessage } from '../../shared/error-message';
import { WorkspaceContext } from '../workspace/workspace-context';

@Component({
  selector: 'app-members',
  imports: [DatePipe, FormsModule],
  template: `
    @if (context.isAdmin()) {
      <form class="row" (ngSubmit)="add()">
        <input name="email" type="email" [(ngModel)]="email" placeholder="Email of a registered user" required aria-label="Member email">
        <select name="role" [(ngModel)]="role" aria-label="Role">
          <option value="MEMBER">Member</option>
          <option value="ADMIN">Admin</option>
        </select>
        <button type="submit" [disabled]="!email.trim()">Add</button>
      </form>
    }
    @if (error()) {<p class="error" role="alert">{{ error() }}</p>}
    <table>
      <thead><tr><th>Email</th><th>Role</th><th>Joined</th></tr></thead>
      <tbody>
        @for (m of members(); track m.userId) {
          <tr><td>{{ m.email }}</td><td>{{ m.role }}</td><td>{{ m.joinedAt | date: 'mediumDate' }}</td></tr>
        }
      </tbody>
    </table>
  `
})
export class MembersComponent {
  private readonly api = inject(ApiService);
  readonly context = inject(WorkspaceContext);

  email = '';
  role: Role = 'MEMBER';
  readonly members = signal<Member[]>([]);
  readonly error = signal('');

  constructor() {
    this.load();
  }

  add(): void {
    this.error.set('');
    this.api.addMember(this.context.id(), this.email.trim(), this.role).subscribe({
      next: () => {
        this.email = '';
        this.load();
      },
      error: e => this.error.set(errorMessage(e))
    });
  }

  private load(): void {
    this.api.members(this.context.id()).subscribe({ next: m => this.members.set(m), error: e => this.error.set(errorMessage(e)) });
  }
}
