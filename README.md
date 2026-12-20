# querty: AI Knowledge Assistant

A multi-workspace service that ingests a team's documents (PDF, Markdown) and answers questions about them with citations. Built with Java 21, Spring Boot 4.1, Spring AI 2.0 and Angular.

Full design: [docs/Solution_Design_AI_Knowledge_Assistant.docx](docs/Solution_Design_AI_Knowledge_Assistant.docx)

## Layout

```
querty/
├── assistant/     Spring Boot service (API + ingestion worker, one jar)
├── frontend/      Angular app
├── eval/          answer-quality test set and runner
├── infra/         docker-compose, Prometheus, Grafana
├── docs/          design documents
└── .github/       CI
```

The same jar runs as:

| Mode | How | What it does |
| --- | --- | --- |
| API | default profile | REST endpoints, question answering, SSE streaming; re-sends jobs for documents stuck in QUEUED |
| Worker | `--spring.profiles.active=worker` | No web server; consumes ingestion jobs from RabbitMQ (extract text, chunk, embed, store) |
| Local | `--spring.profiles.active=local` | API and worker in one process, for development |
| Gemini | add `gemini`, e.g. `local,gemini`, and set `GEMINI_API_KEY` | Answers from Google Gemini (free tier) instead of OpenAI; test documents only, as free-tier prompts may be used by Google |

## Run locally

Prerequisites: Java 21, Node 20+, Docker Desktop, an OpenAI API key (or a Gemini key with the `gemini` profile).

```bash
# 1. Start PostgreSQL (pgvector), Redis, RabbitMQ, SeaweedFS (S3), Ollama, Prometheus, Grafana
docker compose -f infra/docker-compose.yml up -d

# 2. Set your OpenAI key (PowerShell: $env:OPENAI_API_KEY="sk-...")
export OPENAI_API_KEY=sk-...

# 3. Start the app (API + ingestion worker in one process)
cd assistant
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

```bash
# 4. Start the web app (Node 20+), then open http://localhost:4200
cd frontend
npm install
npm start
```

| Tool | URL |
| --- | --- |
| Web app | http://localhost:4200 |
| Swagger UI | http://localhost:8080/swagger-ui.html |
| Health | http://localhost:8080/actuator/health |
| RabbitMQ UI | http://localhost:15672 (guest / guest) |
| SeaweedFS S3 API | http://localhost:8333 (access key `assistant` / `assistant-secret`) |
| SeaweedFS file browser | http://localhost:8888/buckets/assistant-documents/ |
| Grafana | http://localhost:3000 (admin / admin) |

The `local` profile uses a built-in development JWT secret. Anywhere else, set `JWT_SECRET` (32+ characters).

## API (so far)

| Method | Endpoint | Who | Purpose |
| --- | --- | --- | --- |
| POST | `/api/auth/register` | Anyone | Create an account |
| POST | `/api/auth/login` | Anyone | Get an access token (15 min) and a refresh token (7 days) |
| POST | `/api/auth/refresh` | Refresh token | Get a new token pair |
| POST | `/api/workspaces` | Logged in | Create a workspace; creator becomes admin |
| GET | `/api/workspaces` | Logged in | List my workspaces with my role |
| GET | `/api/workspaces/{id}/members` | Member | List members |
| POST | `/api/workspaces/{id}/members` | Admin | Add a registered user by email |
| POST | `/api/workspaces/{id}/documents` | Member | Upload a PDF or `.md` file (max 25 MB). 202 + `QUEUED` when new; 200 + the existing document if identical content is already there |
| GET | `/api/workspaces/{id}/documents?page=0&size=20` | Member | List documents with status, newest first |
| GET | `/api/workspaces/{id}/documents/{docId}` | Member | One document's status and failure reason |
| DELETE | `/api/workspaces/{id}/documents/{docId}` | Admin | Delete the document and its stored file |
| POST | `/api/workspaces/{id}/questions` | Member | Ask a question. Streams server-sent events: `token` pieces, then `done` with the answer and citations (or `error`). 30 questions per workspace per minute |
| GET | `/api/workspaces/{id}/questions?page=0&size=20` | Member | Question history with answers and citations, newest first |
| GET | `/api/workspaces/{id}/usage?from=2026-12-01&to=2026-12-31` | Member | Questions, cached answers, tokens and estimated cost (default: this month) |

Errors always use one shape: `{"code": "...", "message": "...", "details": {...}}`.

## Test

```bash
cd assistant
./mvnw verify
```

Integration tests start real PostgreSQL, Redis and RabbitMQ through Testcontainers, so Docker must be running. Without Docker they are skipped.

## Deploy

One EC2 server running Docker Compose behind Caddy (HTTPS), with S3 for files, SSM Parameter Store for secrets, ECR for images, and GitHub Actions deploying every push to `main` through OIDC and SSM. Setup steps and costs: [infra/aws/README.md](infra/aws/README.md).

Set `REGISTRATION_ENABLED=false` to close public sign-up (the demo site uses a shared demo account).

## Roadmap

- [x] Phase 0: Foundation (repo, build, local infra, CI)
- [x] Phase 1: Auth and workspaces
- [x] Phase 2: Document upload
- [x] Phase 3: Ingestion worker
- [x] Phase 4: Question answering (hybrid search, SSE, cache, rate limits)
- [x] Phase 5: Angular front end
- [ ] Phase 6: Evaluation
- [ ] Phase 7: Observability and hardening
- [ ] Phase 8: Deploy and present
