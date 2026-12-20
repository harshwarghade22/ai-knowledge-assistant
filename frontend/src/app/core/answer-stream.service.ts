import { Injectable, inject } from '@angular/core';
import { AnswerResponse, ApiError } from './api.models';
import { AuthService } from './auth.service';
import { SseParser } from './sse-parser';

export interface AnswerHandlers {
  onText(text: string): void;
  onDone(answer: AnswerResponse): void;
  onError(error: ApiError): void;
}

/**
 * Asks a question and reads the streamed answer. Uses fetch() rather than EventSource, because
 * EventSource can only send GET requests without an Authorization header.
 */
@Injectable({ providedIn: 'root' })
export class AnswerStreamService {
  private readonly auth = inject(AuthService);

  async ask(workspaceId: string, question: string, handlers: AnswerHandlers, signal?: AbortSignal): Promise<void> {
    try {
      const token = await this.auth.accessToken();
      const response = await fetch(`/api/workspaces/${workspaceId}/questions`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}) },
        body: JSON.stringify({ question }),
        signal
      });
      if (!response.ok || !response.body) {
        // Membership, rate limit and validation fail as normal JSON errors before streaming starts
        handlers.onError(await response.json().catch(() => ({ code: `HTTP_${response.status}`, message: response.statusText })));
        if (response.status === 401) {
          this.auth.logout();
        }
        return;
      }

      const parser = new SseParser(({ event, data }) => {
        const payload = JSON.parse(data);
        if (event === 'token') {
          handlers.onText(payload.text);
        } else if (event === 'done') {
          handlers.onDone(payload as AnswerResponse);
        } else if (event === 'error') {
          handlers.onError(payload as ApiError);
        }
      });
      const reader = response.body.pipeThrough(new TextDecoderStream()).getReader();
      for (;;) {
        const { value, done } = await reader.read();
        if (done) {
          break;
        }
        parser.push(value);
      }
    } catch (error) {
      if ((error as Error)?.name !== 'AbortError') {
        handlers.onError({ code: 'NETWORK_ERROR', message: 'Could not reach the server. Is the backend running?' });
      }
    }
  }
}
