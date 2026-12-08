
# Verification status (8 December 2026)

The project successfully completed `.\mvnw.cmd clean test` using JDK 21. The Maven build and configured test suite completed successfully with the real project dependencies.

The application was also started successfully using the `local` Spring profile.

The following integration scenarios have not yet been fully verified:


| Check | Result |
|---|---|
| Plain-Java core (parsing, chunking, search, review, static rules, security utilities) compiled with JDK 21 `javac` | Passed |
| 21 tests in `src/test/java/.../core` | 21 passed, run with a small stand-in for the JUnit API, **not real JUnit** |
| Type check of main sources against hand-written stand-ins for Spring, Jakarta, Jackson and SLF4J signatures (all except `AiGateway` and `SecurityConfig`) | Passed. Checks this project's own types, not the real library APIs |
| `AiGateway`, `SecurityConfig` | Not compiled |
| `GitHubOAuthStateTest` (2 tests), `ApplicationFlowTest` (4 tests) | Written, **never compiled or run** |
| Application startup, Flyway migrations on MySQL or H2, JPA queries | Not run |
| UI in headless Chromium against a mock API with invented data: 13 routes, search, citation navigation, file tree, branch list, review start, comparison selection, 390 px layout on 5 pages, HTML injection in source text | No console errors, no horizontal overflow, injected markup stayed text |
| Frontend against the real backend (login, CSRF, every endpoint) | Not run |
| Live GitHub OAuth, import and indexing; live LLM and embeddings | Not run |
| Maven launcher scripts, Dockerfile, docker-compose, Postman collection | Not run |
| `analysis` Maven profile (PMD, SpotBugs, OWASP Dependency-Check) | Not run |

## First run checklist
1. `./mvnw test` (Windows: `mvnw.cmd test`). Fix any compile or test error before going further.
2. Start MySQL, run the app, register and sign in.
3. Import a small public repository, index it, search it, run a static-only review.
4. Connect GitHub, then add AI keys, and repeat.
