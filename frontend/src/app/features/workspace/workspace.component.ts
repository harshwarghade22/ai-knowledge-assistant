import { Component, inject, input, signal } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { Workspace } from '../../core/api.models';
import { ApiService } from '../../core/api.service';
import { WorkspaceContext } from './workspace-context';

/** Shell for one workspace: name, tabs, and the selected tab's page. */
@Component({
  selector: 'app-workspace',
  imports: [RouterLink, RouterLinkActive, RouterOutlet],
  providers: [WorkspaceContext],
  template: `
    <a routerLink="/workspaces" class="muted">← All workspaces</a>
    <h1>{{ context.workspace()?.name ?? '…' }}</h1>
    <nav class="tabs">
      <a routerLink="chat" routerLinkActive="active">Ask</a>
      <a routerLink="documents" routerLinkActive="active">Documents</a>
      <a routerLink="history" routerLinkActive="active">History &amp; usage</a>
      <a routerLink="members" routerLinkActive="active">Members</a>
    </nav>
    @if (missing()) {
      <p class="error" role="alert">Workspace not found, or you are not a member.</p>
    } @else if (context.workspace()) {
      <router-outlet />
    }
  `
})
export class WorkspaceComponent {
  readonly id = input.required<string>();
  readonly context = inject(WorkspaceContext);
  readonly missing = signal(false);

  constructor() {
    // There is no GET /api/workspaces/{id}; the list gives the name and the caller's role
    inject(ApiService).workspaces().subscribe(list => {
      const found = list.find(w => w.id === this.id());
      this.missing.set(!found);
      this.context.workspace.set(found ?? null);
    });
  }
}
