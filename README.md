# RepoMind AI
AI-powered code review and repository intelligence, built with Java 21 and Spring Boot.

> **Status:** Build successful with JDK 21; application startup verified using the local profile. Some end-to-end functionality and integration scenarios remain to be verified. See [docs/VERIFICATION.md](docs/VERIFICATION.md).

## 1. Introduction and problem
Joining an unfamiliar codebase is slow, and reviews that look at isolated snippets miss context. RepoMind imports a GitHub repository, indexes it, lets you search and question it with source citations, and reviews it with deterministic rules plus optional AI analysis.

## 2. Features
- Session login with BCrypt and CSRF; profile, password change, account deletion.
- GitHub OAuth, public and private import, branches, background indexing with progress, cancel, retry and incremental re-index.
- File explorer, source viewer with line numbers and highlighting.
- BM25 + vector search fused with Reciprocal Rank Fusion; clearly labelled lexical fallback.
- Repository assistant with conversation history and clickable citations.
- Reviews of a repository, branch, directory, file, commit or pull request; history and comparison.
- Dashboard, preferences, notifications.

Without any keys: accounts, public import, indexing, explorer, lexical search, static reviews and the dashboard are designed to work. The assistant then returns excerpts only.

## Technology

Java 21, Spring Boot 3.4.5 (Web, Security, Data JPA, Validation), Spring AI 1.0.0 (OpenAI-compatible API client configured with Ollama), Ollama (local LLM runtime), MySQL 8, Flyway, HTML/CSS/Vanilla JavaScript, JUnit 5, Mockito, H2 (tests only).

## 4. Architecture
![Architecture](docs/architecture.png)

- **Parsing:** Java uses the JDK compiler tree API (parse only, nothing executed). JavaScript/TypeScript, Python, SQL, Markdown and YAML use line patterns. JSON and XML are chunked by size.
- **Chunking:** cut at method or section boundaries, at most 80 lines, with file, line range, symbol and commit.
- **Search:** Okapi BM25 in memory; exact cosine similarity over embeddings stored as blobs; RRF `weight / (k + rank)`, configurable under `repomind.search`.
- **Review:** static rules (hard-coded secrets, private keys, empty catch, SQL concatenation, string `==`, long method, `printStackTrace`, `eval`/`exec`), then optional AI. An AI finding is saved only if its enums and line range are valid and its quoted evidence occurs in those lines. AI findings are always `POTENTIAL`. This verifies location, not correctness.
- **Comparison:** fingerprint = path, category, rule and whitespace-free code, never line numbers. "Potentially resolved" requires that the code is gone from a re-reviewed scope.

Severity: CRITICAL directly exploitable or certain data loss; HIGH likely security weakness or crash; MEDIUM bug or performance risk under conditions; LOW maintainability; INFORMATIONAL advice.

## 5. Folder structure
```
src/main/java/com/example/repomindai/
  ai  assistant  chunking  config  controller  dto  entity  exception  github
  indexing  parsing  repository  retrieval  review  search  security  service
  staticanalysis  utility
src/main/resources/{application.yml, db/migration, static}
src/test/java        core (no Spring) and integration tests
docs/  postman/
```

## 6. Database and ER diagram
Flyway owns the schema (`ddl-auto: none`). Every user-owned tree cascades on delete, and services check ownership before reading child rows. Beyond the usual tables there is `review_files`, a snapshot used for comparison.

![ER diagram](docs/er-diagram.png)

## 7. API
See [docs/API.md](docs/API.md) and `postman/RepoMindAI.postman_collection.json`.

## 8. Setup

### Requirements
JDK 21 (a JDK, not a JRE), MySQL 8 or Docker, internet access for the first Maven download.

### MySQL
```sql
CREATE DATABASE repomind CHARACTER SET utf8mb4;
CREATE USER 'repomind'@'localhost' IDENTIFIED BY 'change-me';
GRANT ALL PRIVILEGES ON repomind.* TO 'repomind'@'localhost';
```
Tables are created on first start.


### Configure

Copy the example environment file:

```bash
cp .env.example .env
```

Configure the required database credentials, GitHub OAuth credentials, and encryption key in `.env`.

For local IntelliJ development:

1. Create `src/main/resources/application-local.yml` using `application-local.yml.example` as a reference.
2. Configure your local MySQL credentials and AI provider.
3. In IntelliJ, open Run > Edit Configurations.
4. Set Active profiles to `local`.

The local configuration file contains machine-specific settings and must not be committed.

### Run locally

```bash
./mvnw spring-boot:run
```

On Windows:

```powershell
.\mvnw.cmd spring-boot:run
```

Open http://localhost:8080.

### Docker

Configure `.env` with DB_PASSWORD and MYSQL_ROOT_PASSWORD, then run:

```bash
docker compose up --build
```



## 9. Environment variables
| Variable | Purpose |
|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | MySQL |
| `MYSQL_ROOT_PASSWORD` | Docker Compose only |
| `ENCRYPTION_KEY` | Base64 of 32 bytes (`openssl rand -base64 32`); encrypts GitHub tokens |
| `GITHUB_CLIENT_ID`, `GITHUB_CLIENT_SECRET`, `GITHUB_REDIRECT_URI` | OAuth |
| `AI_API_KEY`, `AI_BASE_URL`, `AI_CHAT_MODEL` | LLM |
| `EMBEDDING_API_KEY`, `EMBEDDING_BASE_URL`, `EMBEDDING_MODEL` | Embeddings |
| `COOKIE_SECURE`, `SESSION_TIMEOUT`, `SERVER_PORT` | Set `COOKIE_SECURE=true` behind HTTPS |

## 10. GitHub OAuth
1. GitHub > Settings > Developer settings > OAuth Apps > New OAuth App.
2. Homepage `http://localhost:8080`, callback `http://localhost:8080/api/github/callback`.
3. Put the client id and secret in `.env`, set `ENCRYPTION_KEY`, restart, then Settings > Connect GitHub.

Public access requests only `read:user`. Private access needs the OAuth `repo` scope, which also grants write permission; RepoMind only reads. For true read-only private access, migrate to a GitHub App.

**Rate limits:** indexing makes one API call per new or changed file. Without a connected account GitHub allows about 60 calls per hour, so connect GitHub for anything beyond a very small repository. A failed run keeps saved files, and the next run skips unchanged ones.

## 11. AI provider
Set `AI_API_KEY`. Any OpenAI-compatible API works; give `AI_BASE_URL` without the trailing `/v1`.

## 12. Embedding provider
Set `EMBEDDING_API_KEY` (it may equal the LLM key), then **re-index**. Changing `EMBEDDING_MODEL` also needs a re-index. Without it, search reports lexical mode.

**Privacy:** with AI enabled, source excerpts, questions and conversation history are sent to your providers. Obvious secrets are masked by pattern first, which cannot catch everything.

## 13. Tests
```bash
./mvnw test
./mvnw -Panalysis verify     # PMD, SpotBugs, OWASP Dependency-Check on RepoMind itself
```
Tests mock GitHub and AI, so no paid access is needed. The first Dependency-Check run downloads a large database. Current results: [docs/VERIFICATION.md](docs/VERIFICATION.md).

## 14. Security design
Imported code is never executed or built. Only validated `owner/name` values reach fixed GitHub hosts and redirects are not followed (SSRF). No archives are downloaded. Tokens are AES-256-GCM encrypted and never sent to the browser. OAuth state is random, single use and expires. The UI inserts repository content as text only, under a Content Security Policy. Repository text is delimited as untrusted data in prompts; this reduces but cannot eliminate prompt injection.

## 15. Troubleshooting
| Symptom | Fix |
|---|---|
| `Access denied` or `Communications link failure` | Check MySQL is running and `DB_*` values |
| `ENCRYPTION_KEY must be 32 bytes` | Generate it with the command above |
| GitHub rate limit message | Connect GitHub, wait, index again |
| `redirect_uri` mismatch | Callback URL must match exactly |
| Java files show no symbols | Run with a JDK; files with syntax errors are chunked by size |
| 403 on a write from Postman | Fetch `/api/auth/csrf` again |

## 16. Known limitations
- Not yet verified end to end (see VERIFICATION).
- Repository static analysis uses this project's own rules. Checkstyle, PMD, SpotBugs and OWASP Dependency-Check are **not** run on imported repositories; Checkstyle is not included at all.
- Single instance: job cancellation, rate limits and the search cache are in memory. Jobs interrupted by a restart are marked failed.
- Vector search and BM25 load a repository's chunks into memory; suitable for small and medium repositories.
- Limits: 1500 files, 300 KB per file, 25 MB per repository, 300 files per review, AI on 12 files of up to 900 lines each. Pull requests read the first 100 changed files; 300 branches are listed.
- Class relationships come from retrieval and imports shown in the viewer; there is no call graph, so "what depends on this" answers may be incomplete.
- Non-Java parsing and syntax highlighting are approximate.
- Branch, commit and pull request reviews take related AI context from the indexed branch.
- No email verification or password reset.
- Screenshots in `docs/screenshots` use invented sample data from a mock API.

## 17. Future improvements
GitHub App authentication, a call graph for Java, a vector database, PMD integration, a persistent job queue, webhooks, Testcontainers tests on MySQL.

## 18. Explaining it in an interview
Good places to start reading: `IndexingService` (background jobs, idempotency through a unique `activeKey`), `RetrievalService` with `ReciprocalRankFusion` (hybrid search), `FindingValidator` (not trusting model output), `ReviewComparator` (identity without line numbers), and `SecurityConfig` (sessions and CSRF). Run it and trace each one yourself before presenting it.
