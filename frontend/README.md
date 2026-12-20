# Frontend

Angular 19 app (standalone components and signals) for the Knowledge Assistant: login, workspaces,
document upload with live status, streamed answers with clickable citations, history, usage and members.

Angular 19 because the dev machine has Node 20; move to Angular 22 once Node 22+ is available.

## Run

Start the backend first (see the root README), then:

```bash
npm install
npm start          # http://localhost:4200, /api is proxied to http://localhost:8080 (proxy.conf.json)
```

## Test

```bash
npm test                                                    # watch mode, opens Chrome
npx ng test --watch=false --browsers=ChromeHeadless         # once, headless
```

## Layout

- `src/app/core` – API types and calls, auth (tokens, refresh, interceptor, guard), the SSE stream reader
- `src/app/features` – one folder per screen
- `src/app/shared` – the answer-with-citations component and small helpers

Answers stream from `POST /api/workspaces/{id}/questions`. The browser's `EventSource` only does GET without
headers, so `AnswerStreamService` uses `fetch()` and `SseParser` splits the stream into `token`, `done` and `error` events.
