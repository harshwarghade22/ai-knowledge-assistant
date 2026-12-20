import { SseEvent, SseParser } from './sse-parser';

describe('SseParser', () => {
  let events: SseEvent[];
  let parser: SseParser;

  beforeEach(() => {
    events = [];
    parser = new SseParser(e => events.push(e));
  });

  it('parses events as the backend sends them', () => {
    parser.push('event:token\ndata:{"text":" Hello"}\n\nevent:done\ndata:{"answer":"x"}\n\n');
    expect(events).toEqual([
      { event: 'token', data: '{"text":" Hello"}' },
      { event: 'done', data: '{"answer":"x"}' }
    ]);
  });

  it('waits for the rest of an event split across chunks', () => {
    parser.push('event:tok');
    parser.push('en\ndata:{"text":"a"');
    expect(events).toEqual([]);
    parser.push('}\n\n');
    expect(events).toEqual([{ event: 'token', data: '{"text":"a"}' }]);
  });

  it('handles CRLF line endings and the optional space after the colon', () => {
    parser.push('event: error\r\ndata: {"code":"X"}\r\n\r\n');
    expect(events).toEqual([{ event: 'error', data: '{"code":"X"}' }]);
  });

  it('joins multi-line data and defaults the event name', () => {
    parser.push('data:line 1\ndata:line 2\n\n');
    expect(events).toEqual([{ event: 'message', data: 'line 1\nline 2' }]);
  });
});
