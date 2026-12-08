# API reference

All endpoints use JSON and a session cookie. Writes need the header `X-XSRF-TOKEN` (get it from `GET /api/auth/csrf`; fetch it again after login and logout). Errors look like `{"error":"message"}`.

| Method | Path |
|---|---|
| GET | `/api/account` |
| PUT | `/api/account` |
| PUT | `/api/account/password` |
| DELETE | `/api/account` |
| GET | `/api/settings/preferences` |
| PUT | `/api/settings/preferences` |
| GET | `/api/settings/ai` |
| GET | `/api/dashboard` |
| GET | `/api/conversations` |
| POST | `/api/conversations` |
| GET | `/api/conversations/{id}/messages` |
| POST | `/api/conversations/{id}/messages` |
| DELETE | `/api/conversations/{id}` |
| GET | `/api/auth/csrf` |
| POST | `/api/auth/register` |
| POST | `/api/auth/login` |
| GET | `/api/github/status` |
| POST | `/api/github/connect` |
| GET | `/api/github/callback` |
| GET | `/api/github/repositories` |
| DELETE | `/api/github/connection` |
| GET | `/api/repositories` |
| POST | `/api/repositories` |
| GET | `/api/repositories/{id}` |
| DELETE | `/api/repositories/{id}` |
| POST | `/api/repositories/{id}/refresh` |
| PUT | `/api/repositories/{id}/branch` |
| GET | `/api/repositories/{id}/branches` |
| GET | `/api/repositories/{id}/revisions` |
| GET | `/api/repositories/{id}/files` |
| GET | `/api/repositories/{id}/files/{fileId}` |
| POST | `/api/repositories/{id}/index` |
| POST | `/api/jobs/{jobId}/cancel` |
| POST | `/api/search` |
| POST | `/api/reviews` |
| GET | `/api/reviews` |
| GET | `/api/reviews/compare` |
| GET | `/api/reviews/{id}` |
| POST | `/api/reviews/{id}/cancel` |
| DELETE | `/api/reviews/{id}` |
| POST | `/api/auth/logout` |

## Query parameters

| Endpoint | Parameters |
|---|---|
| `GET /api/reviews` | `repositoryId`, `branch`, `page` (20 per page) |
| `GET /api/reviews/compare` | `base`, `head` (review ids) |
| `GET /api/conversations` | `repositoryId` |
| `POST /api/github/connect` | `privateAccess` (true or false) |
| `GET /api/github/repositories` | `page` |

Review scopes: `REPOSITORY`, `BRANCH`, `DIRECTORY`, `FILE`, `COMMIT`, `PULL_REQUEST`.
Search modes: `HYBRID`, `LEXICAL`, `SEMANTIC`; the response's `activeMode` says what actually ran.

## Example (curl)

```bash
J=cookies.txt
token() { curl -s -c $J -b $J localhost:8080/api/auth/csrf | sed 's/.*"token":"\([^"]*\)".*/\1/'; }
curl -s -c $J -b $J -H "X-XSRF-TOKEN: $(token)" -H 'Content-Type: application/json' \
  -d '{"email":"asha@example.com","password":"password123"}' localhost:8080/api/auth/login
curl -s -b $J localhost:8080/api/repositories
```

Request bodies for every write are in `postman/RepoMindAI.postman_collection.json`.
