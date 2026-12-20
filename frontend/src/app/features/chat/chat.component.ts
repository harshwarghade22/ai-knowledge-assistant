import { Component, DestroyRef, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Citation } from '../../core/api.models';
import { AnswerStreamService } from '../../core/answer-stream.service';
import { AnswerComponent } from '../../shared/answer.component';
import { WorkspaceContext } from '../workspace/workspace-context';

interface Turn {
  question: string;
  answer: string;
  citations: Citation[];
  done: boolean;
  cached?: boolean;
  latencyMs?: number;
  error?: string;
}

@Component({
  selector: 'app-chat',
  imports: [FormsModule, AnswerComponent],
  template: `
    @for (turn of turns(); track $index) {
      <section class="card turn">
        <p class="question">{{ turn.question }}</p>
        @if (turn.error) {
          <p class="error" role="alert">{{ turn.error }}</p>
        } @else if (turn.answer) {
          <app-answer [text]="turn.answer" [citations]="turn.citations" />
        } @else {
          <p class="muted" aria-live="polite">Searching your documents…</p>
        }
        @if (turn.done && !turn.error) {
          <p class="meta">{{ turn.cached ? 'From cache · ' : '' }}{{ turn.latencyMs }} ms</p>
        }
      </section>
    } @empty {
      <p class="muted">Ask a question about the documents in this workspace. Answers cite their sources.</p>
    }
    <form class="row ask" (ngSubmit)="ask()">
      <textarea name="question" [(ngModel)]="question" maxlength="2000" rows="2" aria-label="Your question"
                placeholder="e.g. How many leave days can I carry over?" (keydown.enter)="onEnter($event)"></textarea>
      <button type="submit" [disabled]="busy() || !question.trim()">Ask</button>
    </form>
  `
})
export class ChatComponent {
  private readonly stream = inject(AnswerStreamService);
  private readonly context = inject(WorkspaceContext);
  private readonly abort = new AbortController();

  question = '';
  readonly turns = signal<Turn[]>([]);
  readonly busy = signal(false);

  constructor() {
    inject(DestroyRef).onDestroy(() => this.abort.abort());
  }

  /** Enter sends; Shift+Enter adds a new line. */
  onEnter(event: Event): void {
    if (!(event as KeyboardEvent).shiftKey) {
      event.preventDefault();
      this.ask();
    }
  }

  async ask(): Promise<void> {
    const question = this.question.trim();
    if (!question || this.busy()) {
      return;
    }
    this.question = '';
    this.busy.set(true);
    this.turns.update(turns => [...turns, { question, answer: '', citations: [], done: false }]);

    await this.stream.ask(this.context.id(), question, {
      onText: text => this.updateLast(t => ({ ...t, answer: t.answer + text })),
      onDone: a => this.updateLast(t => ({
        ...t, answer: a.answer, citations: a.citations, cached: a.cached, latencyMs: a.latencyMs, done: true
      })),
      onError: e => this.updateLast(t => ({ ...t, error: e.message, done: true }))
    }, this.abort.signal);
    this.busy.set(false);
  }

  private updateLast(change: (turn: Turn) => Turn): void {
    this.turns.update(turns => [...turns.slice(0, -1), change(turns[turns.length - 1])]);
  }
}
