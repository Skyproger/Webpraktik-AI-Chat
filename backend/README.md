# Corporate assistant — demo server (Java)

Server for the interface in the repository root. An employee asks a question, the server searches
only the documents that the employee's role may read, and returns a short answer with the source
document, or a neutral refusal.

Everything here runs on **synthetic documents and synthetic accounts**. No corporate data and no
secrets are stored in the repository.

## What works now

- Import of a Markdown corpus with `id`, `title`, `version`, `roles` and a link per document. The
  index is rebuilt from `corpus/` at every start.
- Search restricted to the caller's role. The restriction is part of every SQL query
  (`Store.ALLOWED`), so text of a closed document is never read for another role and never reaches
  the answer step. Term statistics are also counted only over the documents of the role.
- `POST /api/ask` in the shape the interface expects (`src/api.ts`): `answered` with sources, or
  `insufficient_evidence` with empty `sources`. The refusal is byte-identical for "the topic is
  absent" and "the topic is in a closed document".
- Server-side sessions for two demo accounts (`newcomer`, `manager`). The role comes only from the
  session. A role sent by the client in a body, header or query is ignored.
- Login page `/login`, because the interface has no login screen.
- Document pages `/documents/{id}` with the same access check; a closed document returns the same
  404 as a missing one.
- Separate error for a model failure (`503 model_unavailable`), distinct from a refusal.
- Two answer modes behind one interface (`Answerer`):
  - `extractive` (default): no model. The answer is assembled from sentences of the found document.
  - `openai_compatible`: a model behind an OpenAI-compatible `/chat/completions` endpoint.
    Checked by hand with `t-tech/T-lite-it-2.1` in Ollama on 5 questions; the full protocol has not been run with a model yet.

Limits are listed at the end of this file.

## Requirements

- JDK 21 (checked on OpenJDK 21.0.13, Linux aarch64). Maven is downloaded by `./mvnw`.
- Node.js 22.12+ for the interface (see the root README).

No GPU, Docker or external service is needed for the default mode.

## Run

All commands are run from `backend/`.

```bash
cp .env.example .env          # then set DEMO_PASSWORD in .env
./mvnw -q -DskipTests package # builds target/assistant-backend.jar
```

### Variant A — one address (the server serves the built interface)

```bash
(cd .. && npm ci && VITE_ASK_URL=/api/ask npm run build)   # creates ../dist
FRONTEND_DIST=../dist java -jar target/assistant-backend.jar
```

Open <http://127.0.0.1:8080/>. Without a session the server redirects to `/login`.

### Variant B — interface in development mode (`npm run dev`)

```bash
# backend/.env
CORS_ORIGINS=http://localhost:5173
FRONTEND_URL=http://localhost:5173/

# .env.local in the repository root
VITE_ASK_URL=http://localhost:8080/api/ask
```

```bash
java -jar target/assistant-backend.jar     # terminal 1, from backend/
npm run dev                                # terminal 2, from the repository root
```

Open <http://localhost:8080/login>, log in, the server redirects to the interface. Use the host name
`localhost` for both addresses: the session cookie set for `localhost` is not sent to `127.0.0.1`.

To switch the user, open `/login` again and choose the other account. The previous session is ended.

## Verify

```bash
./mvnw test                                        # 42 tests
java -jar target/assistant-backend.jar eval        # question protocol, Markdown report to stdout
```

By hand (replace `change-me` with your `DEMO_PASSWORD`):

```bash
B=http://127.0.0.1:8080
curl -s $B/health
curl -s -c cj.txt -X POST $B/api/login -H 'Content-Type: application/json' \
     -d '{"login":"newcomer","password":"change-me"}'
curl -s -b cj.txt -X POST $B/api/ask -H 'Content-Type: application/json' \
     -d '{"question":"Где взять шаблон брифа и кто его согласует?"}'
```

Without the HTTP server:

```bash
java -jar target/assistant-backend.jar ask --role newcomer "Где взять шаблон брифа и кто его согласует?"
java -jar target/assistant-backend.jar ask --role manager  "Как согласовать скидку для клиента?"
java -jar target/assistant-backend.jar ask --role newcomer "Как согласовать скидку для клиента?"
```

## Demo accounts and scenario

| Login | Role | Sees |
|---|---|---|
| `newcomer` | `newcomer` | 12 common documents |
| `manager` | `manager` | the same 12 plus `discount`, `mgmt-01`, `mgmt-02` |

1. `newcomer`: «Где взять шаблон брифа и кто его согласует?» → answer, source `brief`, the link opens.
2. `manager`: «Как согласовать скидку для клиента?» → answer, source `discount`.
3. `newcomer`, same question → neutral refusal, no title, link or quote of `discount`.
4. Any role: «Как оформить пропуск на парковку?» → neutral refusal (the topic is absent).

## API

All JSON bodies are UTF-8. Every response has `Cache-Control: no-store`.

### `POST /api/ask`

Request: `{"question": "..."}` with the session cookie (or `Authorization: Bearer <token>`).

`200`, the answer is found:

```json
{
  "status": "answered",
  "answer": "Шаблон брифа находится в разделе «Маркетинг» базы знаний. Заполненный бриф согласует руководитель направления.",
  "sources": [
    {
      "document_id": "brief",
      "title": "Регламент «Маркетинг. Работа с брифами»",
      "url": "http://127.0.0.1:8080/documents/brief#sec-1",
      "version": "1.2",
      "excerpt": "Шаблон брифа находится в разделе «Маркетинг» базы знаний. … Заполненный бриф согласует руководитель направления."
    }
  ]
}
```

`200`, there is no confirmed answer in the documents available to the user:

```json
{"status": "insufficient_evidence", "answer": "В доступных материалах нет подтверждённого ответа", "sources": []}
```

- `answered` always has at least one source; `insufficient_evidence` always has `sources: []`.
- `url` is absolute and opens the document page at the cited section. Its prefix is `PUBLIC_BASE_URL`,
  or the address of the request when the variable is empty.
- `excerpt` is a verbatim quote from the document; several quotes are joined with ` … `.
- `version` and `excerpt` are additions to the fields the interface reads now.

### Errors

One shape, never with `status`:

```json
{"error": {"code": "invalid_request", "message": "Вопрос не должен быть пустым."}}
```

| HTTP | `code` | When |
|---|---|---|
| 400 | `invalid_request` | body is not a JSON object; `question` is missing, not a string, blank, or longer than 1500 characters |
| 401 | `unauthenticated` | no session, expired session, or session ended by logout. Checked before the body |
| 401 | `invalid_credentials` | wrong login or password at `/api/login` |
| 404 | `not_found` | unknown route; document does not exist **or is closed to the user** |
| 405 | `method_not_allowed` | wrong HTTP method |
| 503 | `model_unavailable` | the model did not respond or returned an unusable reply; the question can be retried |
| 503 | `index_unavailable` | the document index cannot be read |

### Session

| Route | Purpose |
|---|---|
| `GET /login`, `POST /login` | HTML login form. On success sets the cookie `session` (HttpOnly, SameSite=Lax) and redirects to `FRONTEND_URL` |
| `POST /logout` | ends the session, redirects to `/login` |
| `POST /api/login` | `{"login","password"}` → `{"user": {"login","name","role"}, "token": "..."}` and the same cookie |
| `POST /api/logout` | ends the session |
| `GET /api/me` | `{"user": {...}}` or `401` |

### Documents

- `GET /documents/{id}` — HTML page; the cited section is highlighted through the `#sec-N` anchor.
- `GET /api/documents/{id}` — the same document as JSON: `id`, `title`, `version`, `url`, `sections[{anchor, heading, text}]`.
- `GET /api/documents` — documents available to the current user.

All three require a session and apply the same role check as the search.

### `GET /health`

No session needed: `{"status":"ok","index_ready":true,"documents":15,"answer_mode":"extractive"}`.

## What the interface needs for the working mode

The server works with the current interface as it is. These changes would remove rough edges:

1. On `401` from `/api/ask` send the user to `<server>/login` instead of showing "Не удалось получить ответ".
2. Show the name from `GET /api/me` instead of the fixed «Сотрудник», and add a "switch user" link to `<server>/login`.
3. Show `503 model_unavailable` as a technical failure with retry (this already matches the current error view).
4. After a user switch the page is reloaded by the redirect, so the in-memory chat history is dropped.
   If history is ever kept in `localStorage` in the working mode, it must be cleared on user switch.

## Corpus format

One Markdown file per document in `corpus/`, with YAML front matter:

```markdown
---
id: brief
title: Регламент «Маркетинг. Работа с брифами»
version: "1.2"
roles: [newcomer, manager]
---
## Шаблон брифа

Шаблон брифа находится в разделе «Маркетинг» базы знаний.
```

`roles` lists the roles that may read the document. A document is split into sections by headings;
a source link points at the section. Accounts are in `corpus/users.yaml`. Restart the server after
any change in `corpus/`.

## Connecting a model

Example for [Ollama](https://ollama.com) on the same machine:

```bash
LLM_PROVIDER=openai_compatible
LLM_BASE_URL=http://127.0.0.1:11434/v1
LLM_MODEL=hf.co/t-tech/T-lite-it-2.1-GGUF:Q8_0
```

Step-by-step setup on Windows 11 with an NVIDIA GPU (in Russian): [docs/windows-local-model.md](docs/windows-local-model.md).

- The model receives only the passages found for the caller's role.
- An answer is shown only when the model quotes one of those passages verbatim; otherwise the user
  gets a refusal.
- The server then drops every sentence of the answer that the verified quotes do not support: at
  least 60 % of the sentence's terms and every number in it must occur in the quotes. When no
  sentence passes, the answer is the quotes themselves. The check is lexical; it catches added
  statements and changed figures, not every distortion.
- A timeout, an HTTP error or a malformed reply gives `503 model_unavailable`. The interface aborts
  a request after 15 seconds, so `LLM_TIMEOUT_S` defaults to 12.
- At start the server sends the model one short request, so that a local model server loads the
  model before the first question, and prints `Model ... is ready` or the reason it is not.
- `eval` counts a failed question as a model failure in the report and continues.

`LLM_BASE_URL` decides where document passages are sent. Pointing it at an external service sends
them outside the machine; for a closed contour it must be a local endpoint.

### GigaChat (cloud, synthetic data only)

GigaChat sends document passages to Sber's servers. Use it only with synthetic documents; corporate
documents need the local model.

```bash
LLM_PROVIDER=openai_compatible
LLM_BASE_URL=https://gigachat.devices.sberbank.ru/api/v1
LLM_MODEL=GigaChat-2
LLM_CA_CERT=certs/russian_trusted_root_ca.pem
GIGACHAT_AUTH_KEY=        # "Authorization Key" from the GigaChat API project; keep it only in .env
GIGACHAT_SCOPE=GIGACHAT_API_B2B
```

- With `GIGACHAT_AUTH_KEY` set, the server exchanges the key for an access token at
  `GIGACHAT_OAUTH_URL` (default `https://ngw.devices.sberbank.ru:9443/api/v2/oauth`), caches it and
  requests a new one a minute before it expires. `LLM_API_KEY` must then be empty.
- GigaChat certificates chain to the Russian Trusted Root CA, which the JDK does not trust.
  `LLM_CA_CERT` adds the certificates of a PEM file to the JDK ones. `certs/russian_trusted_root_ca.pem`
  is that root (SHA-256 `D2:6D:2D:02:31:B7:C3:9F:92:CC:73:85:12:BA:54:10:35:19:E4:40:5D:68:B5:BD:70:3E:97:88:CA:8E:CF:31`,
  from gu-st.ru).
- Results on the synthetic protocol: [GigaChat-2](docs/measurements/2026-11-22-lab-run-gigachat-2.md),
  [GigaChat-2-Pro](docs/measurements/2026-11-22-lab-run-gigachat-2-pro.md).
- Tests do not read `backend/.env` (`ENV_FILE` points elsewhere under Maven), so a real key there is
  never used by `./mvnw test`.

## Layout

```
src/main/java/ru/webpraktik/assistant/
  Corpus.java                    parsing and validation of corpus files
  TextProcessor.java             Russian normalisation, stemming, sentence splitting
  Store.java                     SQLite + FTS5 index; every read is filtered by role
  Answerer.java                  answer interface, Draft, Citation, ModelException
  ExtractiveAnswerer.java        answer mode without a model
  OpenAiCompatibleAnswerer.java  answer mode with a model
  GigaChatToken.java             GigaChat access token from the authorization key
  HttpClients.java               HTTP client with extra trusted certificate authorities
  Assistant.java                 question -> search -> answer -> sources / refusal
  Users.java, SessionStore.java  demo accounts and server-side sessions
  ApiController.java             JSON API
  PageController.java            login page, document pages, entry page
  ApiExceptionHandler.java       error shape
  WebConfig.java                 CORS, no-store, files of the built interface
  Cli.java                       ask | eval
corpus/                          15 synthetic documents + users.yaml
eval/protocol.yaml               question protocol
docs/measurements/               dated laboratory runs
```

## Limits of the current demo

- `extractive` mode matches words, not meaning. A question worded differently from the document is
  refused («Кто даёт скидку клиенту?»). It can also add a sentence that shares words with the
  question but does not answer it.
- An answer is built from one document.
- Access is by role only. There are no per-user or per-group rights and no synchronisation with a
  source system.
- Accounts are synthetic, with one shared password; sessions live in memory and are lost on restart.
  There is no rate limit on login and no CSRF token on the login form. This is not production
  authentication and not corporate SSO.
- Document versions are stored and shown, but there is no version history and no update tracking.
- Response time in the reports is measured in-process on 15 documents; it says nothing about a real corpus.
- No connectors to document sources, no document drafts, no deployment package. These are plans.
