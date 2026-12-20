import { Component, computed, input, signal } from '@angular/core';
import { Citation } from '../core/api.models';
import { answerParts } from './answer-parts';

/** An answer with clickable [n] markers and its sources list. Used by chat and history. */
@Component({
  selector: 'app-answer',
  template: `
    <p class="answer">
      @for (part of parts(); track $index) {
        @if (part.citation !== null) {
          <button type="button" class="cite" (click)="selected.set(part.citation)"
                  [attr.aria-label]="'Show source ' + part.citation">{{ part.text }}</button>
        } @else {<span>{{ part.text }}</span>}
      }
    </p>
    @if (citations().length > 0) {
      <ol class="sources">
        @for (c of citations(); track c.number) {
          <li [class.selected]="selected() === c.number" [value]="c.number">
            <strong>{{ c.fileName }}</strong>@if (c.pageNumber) {<span>, page {{ c.pageNumber }}</span>}
            <div class="snippet">{{ c.snippet }}</div>
          </li>
        }
      </ol>
    }
  `
})
export class AnswerComponent {
  readonly text = input.required<string>();
  readonly citations = input<Citation[]>([]);
  readonly parts = computed(() => answerParts(this.text()));
  readonly selected = signal<number | null>(null);
}
