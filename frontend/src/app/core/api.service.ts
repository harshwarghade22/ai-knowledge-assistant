import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { DocumentInfo, Member, Page, QuestionRecord, Role, Usage, Workspace } from './api.models';

/** Plain REST calls. The streamed question endpoint lives in AnswerStreamService. */
@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly http = inject(HttpClient);

  workspaces() {
    return this.http.get<Workspace[]>('/api/workspaces');
  }

  createWorkspace(name: string) {
    return this.http.post<Workspace>('/api/workspaces', { name });
  }

  members(workspaceId: string) {
    return this.http.get<Member[]>(`/api/workspaces/${workspaceId}/members`);
  }

  addMember(workspaceId: string, email: string, role: Role) {
    return this.http.post<Member>(`/api/workspaces/${workspaceId}/members`, { email, role });
  }

  documents(workspaceId: string, page = 0) {
    return this.http.get<Page<DocumentInfo>>(`/api/workspaces/${workspaceId}/documents`, { params: { page, size: 50 } });
  }

  upload(workspaceId: string, file: File) {
    const form = new FormData();
    form.append('file', file);
    return this.http.post<{ document: DocumentInfo; duplicate: boolean }>(`/api/workspaces/${workspaceId}/documents`, form);
  }

  deleteDocument(workspaceId: string, documentId: string) {
    return this.http.delete<void>(`/api/workspaces/${workspaceId}/documents/${documentId}`);
  }

  history(workspaceId: string, page = 0) {
    return this.http.get<Page<QuestionRecord>>(`/api/workspaces/${workspaceId}/questions`, { params: { page, size: 20 } });
  }

  usage(workspaceId: string) {
    return this.http.get<Usage>(`/api/workspaces/${workspaceId}/usage`);
  }
}
