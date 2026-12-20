import { CurrencyPipe, DatePipe, DecimalPipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { QuestionRecord, Usage } from '../../core/api.models';
import { ApiService } from '../../core/api.service';
import { AnswerComponent } from '../../shared/answer.component';
import { errorMessage } from '../../shared/error-message';
import { WorkspaceContext } from '../workspace/workspace-context';

@Component({
  selector: 'app-history',
  imports: [AnswerComponent, CurrencyPipe, DatePipe, DecimalPipe],
  template: `
    @if (usage(); as u) {
      <section class="card stats" aria-label="Usage this month">
        <div><strong>{{ u.questions }}</strong><span>questions this month</span></div>
        <div><strong>{{ u.cachedQuestions }}</strong><span>from cache</span></div>
        <div><strong>{{ u.promptTokens + u.completionTokens | number }}</strong><span>tokens</span></div>
        <div><strong>{{ u.estimatedCostUsd | currency: 'USD' : 'symbol' : '1.2-4' }}</strong><span>estimated cost</span></div>
      </section>
    }
    @if (error()) {<p class="error" role="alert">{{ error() }}</p>}
    @for (q of questions(); track q.id) {
      <details class="card">
        <summary>{{ q.question }} <span class="meta">{{ q.createdAt | date: 'medium' }}{{ q.cached ? ' · cached' : '' }}</span></summary>
        <app-answer [text]="q.answer" [citations]="q.citations" />
      </details>
    } @empty {
      <p class="muted">No questions asked yet.</p>
    }
    @if (page() + 1 < totalPages()) {
      <button type="button" (click)="loadMore()">Load more</button>
    }
  `
})
export class HistoryComponent {
  private readonly api = inject(ApiService);
  private readonly context = inject(WorkspaceContext);

  readonly usage = signal<Usage | null>(null);
  readonly questions = signal<QuestionRecord[]>([]);
  readonly page = signal(0);
  readonly totalPages = signal(0);
  readonly error = signal('');

  constructor() {
    this.api.usage(this.context.id()).subscribe({ next: u => this.usage.set(u), error: e => this.error.set(errorMessage(e)) });
    this.fetch(0);
  }

  loadMore(): void {
    this.fetch(this.page() + 1);
  }

  private fetch(page: number): void {
    this.api.history(this.context.id(), page).subscribe({
      next: p => {
        this.questions.update(list => [...list, ...p.content]);
        this.page.set(p.page);
        this.totalPages.set(p.totalPages);
      },
      error: e => this.error.set(errorMessage(e))
    });
  }
}
