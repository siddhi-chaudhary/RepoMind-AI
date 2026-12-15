# RepoMind AI

AI-powered code review and repository intelligence, built with Java 21 and Spring Boot.

## 1. Introduction

Joining an unfamiliar codebase is time-consuming, and reviewing isolated code snippets often misses important context.

RepoMind AI helps developers understand, search, and review GitHub repositories using AI-powered repository intelligence.

It imports GitHub repositories, indexes their source code, enables hybrid search with source citations, and performs code reviews using deterministic static analysis rules combined with optional AI analysis.

## 2. Features

- Landing page introducing RepoMind AI and its capabilities.
- Session-based authentication with BCrypt and CSRF protection.
- User profile, password change, and account deletion.
- GitHub OAuth integration with public and private repository imports.
- Branch selection and background indexing with progress tracking, cancellation, retry, and incremental re-indexing.
- File explorer with source viewer, line numbers, and syntax highlighting.
- Hybrid search using BM25 and vector similarity, combined through Reciprocal Rank Fusion.
- Clearly labelled lexical search fallback when embeddings are unavailable.
- Repository assistant with conversation history and clickable source citations.
- Code reviews for repositories, branches, directories, files, commits, and pull requests.
- Review history and comparison to identify potentially resolved findings.
- Dashboard, user preferences, and notifications.

Without AI provider credentials, account management, public repository imports, indexing, file exploration, lexical search, static code reviews, and the dashboard are designed to work. The assistant can return source excerpts instead of AI-generated answers.

## 3. Technology Stack

- **Backend:** Java 21, Spring Boot 3.4.5
- **Frameworks:** Spring Web, Spring Security, Spring Data JPA, Spring Validation
- **AI Integration:** Spring AI 1.0.0, Ollama
- **Database:** MySQL 8, Flyway
- **Frontend:** HTML, CSS, Vanilla JavaScript
- **Testing:** JUnit 5, Mockito, H2 (tests only)
- **Build Tool:** Maven

## 4. Architecture

![Architecture](docs/architecture.png)

### Parsing
- Java files are parsed using the JDK compiler tree API in parse-only mode. Repository code is never executed.
- JavaScript/TypeScript, Python, SQL, Markdown, and YAML use line-pattern-based parsing.
- JSON and XML files are chunked by size.

### Chunking
- Code is divided at method or section boundaries.
- Each chunk contains a maximum of 80 lines.
- Metadata includes file path, line range, symbol, and commit information.

### Search
- Okapi BM25 for lexical search.
- Exact cosine similarity for vector search using embeddings stored as blobs.
- Reciprocal Rank Fusion (RRF) combines search results using the configurable formula:

  `weight / (k + rank)`

- Search configuration is managed through `repomind.search`.

### Code Review
- Deterministic static analysis rules identify potential issues such as:
    - Hard-coded secrets and private keys.
    - Empty catch blocks.
    - SQL string concatenation.
    - String comparison using `==`.
    - Long methods.
    - `printStackTrace()`.
    - `eval()` and `exec()` usage.
- Optional AI analysis provides additional findings.
- AI findings are validated for valid enums, line ranges, and matching source evidence before being saved.
- AI-generated findings are always classified as `POTENTIAL`.

### Review Comparison
- Findings are identified using fingerprints based on file path, category, rule, and whitespace-free code rather than line numbers.
- A finding is marked as potentially resolved only when its associated code is no longer present in a re-reviewed scope.

### Severity Levels

| Severity | Meaning |
|---|---|
| CRITICAL | Directly exploitable issue or certain data loss |
| HIGH | Likely security weakness or crash |
| MEDIUM | Bug or performance risk under certain conditions |
| LOW | Maintainability issue |
| INFORMATIONAL | General advice |

## 5. Project Structure

```text
src/main/java/com/example/repomindai/
    ai/
    assistant/
    chunking/
    config/
    controller/
        LandingController.java
    dto/
    entity/
    exception/
    github/
    indexing/
    parsing/
    repository/
    retrieval/
    review/
    search/
    security/
    service/
    staticanalysis/
    utility/

src/main/resources/
    application.yml
    db/migration/
    landing/
        index.html
    static/
        css/
            landing.css
        js/
            landing.js

src/test/java/
    core and integration tests
    controller/
        LandingControllerTest.java (optional)

docs/
postman/
```

## 6. Database and ER Diagram

Flyway manages database schema migrations, with Hibernate `ddl-auto` configured to `none`.

User-owned data follows cascading deletion rules, and services verify ownership before accessing child records.

The `review_files` table stores snapshots used for review comparison.

![ER Diagram](docs/er-diagram.png)

## 7. API Documentation

For API details, refer to:

- [API Documentation](docs/API.md)
- `postman/RepoMindAI.postman_collection.json`

## 8. Setup and Installation

### Requirements

- JDK 21 (a JDK, not a JRE).
- MySQL 8 or Docker.
- Internet access for the initial Maven dependency download.

### Database Setup

Create the database and user in MySQL:

```sql
CREATE DATABASE repomind CHARACTER SET utf8mb4;

CREATE USER 'repomind'@'localhost'
IDENTIFIED BY 'change-me';

GRANT ALL PRIVILEGES ON repomind.*
TO 'repomind'@'localhost';
```

Database tables are created automatically through Flyway migrations on the first application startup.

### Environment Configuration

Copy the example environment file:

```bash
cp .env.example .env
```

Configure the required database credentials, GitHub OAuth credentials, and encryption key in `.env`.

For local IntelliJ development:

1. Create `src/main/resources/application-local.yml` using `application-local.yml.example` as a reference.
2. Configure your local MySQL credentials and AI provider.
3. Open Run > Edit Configurations in IntelliJ.
4. Set Active profiles to `local`.

The local configuration file contains machine-specific settings and must not be committed to GitHub.

### Run Locally

```bash
./mvnw spring-boot:run
```

On Windows:

```powershell
.\mvnw.cmd spring-boot:run
```

Open the application at:

http://localhost:8080

### Docker Setup

Configure `.env` with `DB_PASSWORD` and `MYSQL_ROOT_PASSWORD`, then execute:

```bash
docker compose up --build
```

## 9. Environment Variables

| Variable | Purpose |
|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | MySQL database connection |
| `MYSQL_ROOT_PASSWORD` | Docker Compose database configuration |
| `ENCRYPTION_KEY` | Base64-encoded 32-byte key used to encrypt GitHub tokens |
| `GITHUB_CLIENT_ID`, `GITHUB_CLIENT_SECRET`, `GITHUB_REDIRECT_URI` | GitHub OAuth configuration |
| `AI_API_KEY`, `AI_BASE_URL`, `AI_CHAT_MODEL` | AI language model configuration |
| `EMBEDDING_API_KEY`, `EMBEDDING_BASE_URL`, `EMBEDDING_MODEL` | Embedding provider configuration |
| `COOKIE_SECURE`, `SESSION_TIMEOUT`, `SERVER_PORT` | Session, cookie, and server configuration |

Generate an encryption key using:

```bash
openssl rand -base64 32
```

Set `COOKIE_SECURE=true` when running behind HTTPS.

## 10. GitHub OAuth Configuration

1. Open GitHub Settings.
2. Navigate to Developer Settings > OAuth Apps.
3. Create a new OAuth application.
4. Configure the homepage URL:

   `http://localhost:8080`

5. Configure the callback URL:

   `http://localhost:8080/api/github/callback`

6. Add the client ID and client secret to `.env`.
7. Configure `ENCRYPTION_KEY`.
8. Restart the application and navigate to Settings > Connect GitHub.

### Permissions

Public repository access requests only the `read:user` scope.

Private repository access requires the OAuth `repo` scope, which also grants write permission at the authorization level. RepoMind itself only performs read operations.

For true read-only private repository access, GitHub App authentication would be a better approach.

### GitHub API Rate Limits

Indexing makes one API call per new or changed file.

Without an authenticated GitHub account, the API generally allows approximately 60 requests per hour.

Connecting GitHub is recommended when working with repositories beyond a very small size.

If an indexing operation fails, already saved files are retained, and subsequent indexing skips unchanged files.

## 11. AI Provider Configuration

RepoMind supports OpenAI-compatible AI APIs, including locally hosted models through Ollama.

Configure the following variables:

- `AI_API_KEY`
- `AI_BASE_URL`
- `AI_CHAT_MODEL`

The base URL should not include the trailing `/v1`.

## 12. Embedding Provider Configuration

Configure:

- `EMBEDDING_API_KEY`
- `EMBEDDING_BASE_URL`
- `EMBEDDING_MODEL`

The embedding API key can be the same as the language model API key.

After changing the embedding provider or model, re-index the repository to generate compatible embeddings.

Without an embedding provider, the application falls back to lexical search.

### Privacy Considerations

When AI features are enabled, source-code excerpts, user questions, and conversation history are sent to the configured AI providers.

Obvious secrets are masked using pattern-based detection before sending, but this cannot identify every possible secret.

## 13. Testing and Verification

Run the test suite:

```bash
./mvnw test
```

Run additional static analysis and dependency checks:

```bash
./mvnw -Panalysis verify
```

The analysis profile includes:

- PMD
- SpotBugs
- OWASP Dependency-Check

Tests mock GitHub and AI integrations, so paid API access is not required.

For verification details, see [docs/VERIFICATION.md](docs/VERIFICATION.md).

## 14. Security Design

- Imported repository code is never executed or built.
- Only validated `owner/name` values are used for GitHub requests.
- Requests use fixed GitHub hosts, and redirects are not followed to reduce SSRF risks.
- Repository archives are not downloaded.
- GitHub tokens are encrypted using AES-256-GCM and are never exposed to the browser.
- OAuth state is random, single-use, and expires.
- Repository content is inserted into the UI as text rather than executable HTML.
- Content Security Policy (CSP) provides additional browser-side protection.
- Repository text is treated as untrusted input in AI prompts to reduce prompt-injection risks.

These protections reduce security risks but cannot eliminate every possible vulnerability.

## 15. Troubleshooting

| Problem | Possible Solution |
|---|---|
| `Access denied` or `Communications link failure` | Check whether MySQL is running and verify the `DB_*` values. |
| `ENCRYPTION_KEY must be 32 bytes` | Generate a valid Base64-encoded 32-byte key. |
| GitHub rate limit message | Connect GitHub, wait, and retry indexing. |
| `redirect_uri` mismatch | Ensure the callback URL matches exactly. |
| Java files show no symbols | Run the application using a JDK. Files with syntax errors are chunked by size. |
| 403 error when making a write request through Postman | Fetch `/api/auth/csrf` again. |

## 16. Known Limitations

- AI-generated responses and review findings may occasionally contain unnecessary warnings, additional explanations, or irrelevant information. AI output should be treated as assistance rather than a definitive assessment.
- Static analysis uses RepoMind's own predefined rules. PMD, SpotBugs, and OWASP Dependency-Check are not applied to imported repositories.
- The application is designed for a single-instance deployment. Job cancellation, rate limits, and search caching are maintained in memory.
- Jobs interrupted by an application restart are marked as failed.
- BM25 and vector search load repository chunks into memory, making the current implementation more suitable for small and medium-sized repositories.
- Repository limits include 1,500 files, 300 KB per file, and 25 MB per repository.
- A review can process up to 300 files, while AI analysis is limited to 12 files of up to 900 lines each.
- Pull request reviews read the first 100 changed files, and branch listings are limited to 300 branches.
- There is no complete Java call graph. Dependency-related answers rely on retrieved code and imports, so some relationships may be missed.
- Parsing and syntax highlighting for non-Java languages are approximate.
- Branch, commit, and pull request reviews retrieve related AI context from the indexed branch.
- Email verification and password reset functionality are not currently implemented.

## 17. Future Improvements

- GitHub App authentication for more appropriate read-only private repository access.
- Java call graph analysis for better dependency and relationship understanding.
- Persistent background job processing to support application restarts and multi-instance deployments.
- Testcontainers-based integration testing with MySQL.

---

**RepoMind AI** — Understand repositories. Search with context. Review with confidence.