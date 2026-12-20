import { Injectable, computed, signal } from '@angular/core';
import { Workspace } from '../../core/api.models';

/** The open workspace, shared by the tabs under WorkspaceComponent. */
@Injectable()
export class WorkspaceContext {
  readonly workspace = signal<Workspace | null>(null);
  readonly id = computed(() => this.workspace()!.id);
  readonly isAdmin = computed(() => this.workspace()?.role === 'ADMIN');
}
