import { Routes } from '@angular/router';
import { authGuard } from './core/auth.guard';
import { LoginComponent } from './features/auth/login.component';
import { ChatComponent } from './features/chat/chat.component';
import { DocumentsComponent } from './features/documents/documents.component';
import { HistoryComponent } from './features/history/history.component';
import { MembersComponent } from './features/members/members.component';
import { WorkspaceComponent } from './features/workspace/workspace.component';
import { WorkspacesComponent } from './features/workspaces/workspaces.component';

export const routes: Routes = [
  { path: 'login', component: LoginComponent },
  { path: 'workspaces', component: WorkspacesComponent, canActivate: [authGuard] },
  {
    path: 'workspaces/:id',
    component: WorkspaceComponent,
    canActivate: [authGuard],
    children: [
      { path: 'chat', component: ChatComponent },
      { path: 'documents', component: DocumentsComponent },
      { path: 'history', component: HistoryComponent },
      { path: 'members', component: MembersComponent },
      { path: '', redirectTo: 'chat', pathMatch: 'full' }
    ]
  },
  { path: '**', redirectTo: 'workspaces' }
];
