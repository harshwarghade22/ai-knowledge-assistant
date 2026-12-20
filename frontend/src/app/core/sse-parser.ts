export interface SseEvent {
  event: string;
  data: string;
}

/**
 * Splits a server-sent-events stream into events. Text arrives in arbitrary pieces, so a piece
 * can end mid-event; incomplete text is kept until the blank line that ends the event arrives.
 */
export class SseParser {
  private buffer = '';

  constructor(private readonly onEvent: (event: SseEvent) => void) {}

  push(chunk: string): void {
    this.buffer += chunk.replace(/\r\n?/g, '\n');
    let end: number;
    while ((end = this.buffer.indexOf('\n\n')) >= 0) {
      const block = this.buffer.slice(0, end);
      this.buffer = this.buffer.slice(end + 2);
      this.emit(block);
    }
  }

  private emit(block: string): void {
    let event = 'message';
    const data: string[] = [];
    for (const line of block.split('\n')) {
      if (line.startsWith('event:')) {
        event = line.slice('event:'.length).trim();
      } else if (line.startsWith('data:')) {
        data.push(line.slice('data:'.length).replace(/^ /, ''));
      }
    }
    if (data.length > 0) {
      this.onEvent({ event, data: data.join('\n') });
    }
  }
}
