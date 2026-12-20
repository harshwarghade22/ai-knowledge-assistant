import { DatePipe } from '@angular/common';
import { Component, DestroyRef, inject, signal } from '@angular/core';
import { DocumentInfo } from '../../core/api.models';
import { ApiService } from '../../core/api.service';
import { errorMessage } from '../../shared/error-message';
import { WorkspaceContext } from '../workspace/workspace-context';

const POLL_MS = 2000;

@Component({
  selector: 'app-documents',
  imports: [DatePipe],
  template: `
    <label class="drop" [class.over]="dragging()"
           (dragover)="$event.preventDefault(); dragging.set(true)" (dragleave)="dragging.set(false)"
           (drop)="onDrop($event)">
      <input type="file" accept=".pdf,.md,.txt,application/pdf,text/markdown,text/plain" multiple
             (change)="onPick($event)">
      Drop PDF, Markdown or text files here, or click to choose (max 20 MB each)
    </label>
    @if (message()) {<p class="muted" role="status">{{ message() }}</p>}
    @if (error()) {<p class="error" role="alert">{{ error() }}</p>}
    <table>
      <thead><tr><th>File</th><th>Status</th><th>Uploaded</th><th></th></tr></thead>
      <tbody>
        @for (d of documents(); track d.id) {
          <tr>
            <td>{{ d.fileName }}</td>
            <td><span class="status" [class]="d.status.toLowerCase()">{{ d.status }}</span>
              @if (d.failureReason) {<div class="error small">{{ d.failureReason }}</div>}
            </td>
            <td>{{ d.createdAt | date: 'medium' }}</td>
            <td>@if (context.isAdmin()) {<button type="button" class="link danger" (click)="remove(d)">Delete</button>}</td>
          </tr>
        } @empty {
          <tr><td colspan="4" class="muted">No documents yet.</td></tr>
        }
      </tbody>
    </table>
  `
})
export class DocumentsComponent {
  private readonly api = inject(ApiService);
  readonly context = inject(WorkspaceContext);

  readonly documents = signal<DocumentInfo[]>([]);
  readonly dragging = signal(false);
  readonly message = signal('');
  readonly error = signal('');
  private timer?: ReturnType<typeof setTimeout>;

  constructor() {
    this.load();
    inject(DestroyRef).onDestroy(() => clearTimeout(this.timer));
  }

  onPick(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.uploadAll(Array.from(input.files ?? []));
    input.value = '';
  }

  onDrop(event: DragEvent): void {
    event.preventDefault();
    this.dragging.set(false);
    this.uploadAll(Array.from(event.dataTransfer?.files ?? []));
  }

  remove(document: DocumentInfo): void {
    if (!confirm(`Delete ${document.fileName}? Its chunks and cached answers are removed too.`)) {
      return;
    }
    this.api.deleteDocument(this.context.id(), document.id).subscribe({
      next: () => this.load(),
      error: e => this.error.set(errorMessage(e))
    });
  }

  private uploadAll(files: File[]): void {
    this.error.set('');
    for (const file of files) {
      this.api.upload(this.context.id(), file).subscribe({
        next: result => {
          this.message.set(result.duplicate ? `${file.name} was already uploaded.` : `${file.name} uploaded.`);
          this.load();
        },
        error: e => this.error.set(`${file.name}: ${errorMessage(e)}`)
      });
    }
  }

  /** Reloads, and keeps reloading every 2 s while any document is still being processed. */
  private load(): void {
    clearTimeout(this.timer);
    this.api.documents(this.context.id()).subscribe({
      next: page => {
        this.documents.set(page.content);
        if (page.content.some(d => d.status === 'QUEUED' || d.status === 'PROCESSING')) {
          this.timer = setTimeout(() => this.load(), POLL_MS);
        }
      },
      error: e => this.error.set(errorMessage(e))
    });
  }
}
