import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Workspace } from '../../core/api.models';
import { ApiService } from '../../core/api.service';
import { errorMessage } from '../../shared/error-message';

@Component({
  selector: 'app-workspaces',
  imports: [FormsModule, RouterLink],
  template: `
    <h1>Workspaces</h1>
    <form class="row" (ngSubmit)="create()">
      <input name="name" [(ngModel)]="name" placeholder="New workspace name" maxlength="100" required aria-label="New workspace name">
      <button type="submit" [disabled]="!name.trim()">Create</button>
    </form>
    @if (error()) {<p class="error" role="alert">{{ error() }}</p>}
    <ul class="list">
      @for (w of workspaces(); track w.id) {
        <li><a [routerLink]="['/workspaces', w.id]">{{ w.name }}</a> <span class="badge">{{ w.role }}</span></li>
      } @empty {
        <li class="muted">No workspaces yet. Create one to upload documents.</li>
      }
    </ul>
  `
})
export class WorkspacesComponent {
  private readonly api = inject(ApiService);

  name = '';
  readonly workspaces = signal<Workspace[]>([]);
  readonly error = signal('');

  constructor() {
    this.load();
  }

  create(): void {
    this.api.createWorkspace(this.name.trim()).subscribe({
      next: () => {
        this.name = '';
        this.load();
      },
      error: e => this.error.set(errorMessage(e))
    });
  }

  private load(): void {
    this.api.workspaces().subscribe({
      next: list => this.workspaces.set(list),
      error: e => this.error.set(errorMessage(e))
    });
  }
}
