# MysticaHub

A web app for operating a Minecraft server (start/stop, console, backing up and updating worlds) and sharing files.
Production: https://mystica.jp

## Layout

| Path | Contents |
|---|---|
| `frontend/` | React 19 + Vite (JavaScript). UI |
| `backend/` | Spring Boot 4 + Java 25 + PostgreSQL. API, WebSocket, Minecraft process management |
| `nginx/`, `deploy/`, `docker-compose.yml` | Production setup |
| `.github/workflows/` | `build.yml` (tests and image build), `deploy.yml` (manual deploy) |

`minecraft-data/`, `minecraft-backups/`, and `minecraft-changes/` hold real world data and are not managed by Git. Do not change or delete them unless asked.

## Commands

```sh
# Run in frontend/. /api and /ws are proxied to localhost:8080
npm run dev
npm run lint
npm run build

# Run in backend/ (use .\gradlew.bat on Windows). Do not run unscoped tests locally
./gradlew test --tests "*ServerPermissionTest"
```

## Workflow

- Work on `dev` and merge into `main` through a PR. Commit and push only when asked.
- Another session may be editing the same working tree. Do not revert or include in your commits changes you did not make.
- When changing API format, permissions, or error codes, check both frontend and backend.
- Report problems outside the scope of the request without fixing them.

## Writing

- For Japanese/English translations or prose (UI text, commit messages, PR descriptions), delegate to a lower-token subagent (Agent tool with `model: "haiku"`). No per-use permission is needed to start it.
  - Send all prose needed for one task in one batch. Pass the screen location, tone, key names, and the notation rules below. Check results before using them.
  - Chat replies and code comments are excluded.
- Always write "Minecraft" in full. Same in UI, comments, commits, and replies.
- Write commit messages in Japanese: a one-line subject stating what changes, then bullets for details if needed.
- Write Claude configuration (`CLAUDE.md`, `.claude/rules/`, `.claude/skills/`) in English to save tokens. Keep Japanese only where the exact wording matters, such as trigger phrases.

## Detailed rules

These are in `.claude/rules/`. All except `security.md` load when you handle the matching files.
If you are only creating new files or designing, and the rules are not loaded yet, read the relevant ones first.

- frontend: `frontend/code-style.md`, `frontend/i18n.md`, `frontend/testing.md`
- backend: `backend/code-style.md`, `backend/security.md`, `backend/testing.md`, `backend/world-data.md`
- Production setup: `deploy.md`. Deploy steps are in the `deploy` skill.


## Python Execution Rules
- Keep Python script stdout strictly limited to counts, summaries, and specific error lines.
- Never print() entire JSON objects, CSV files, or large arrays. If inspection is needed, print only the first 3–5 rows or write the output to a file.
- Run targeted tests/scripts rather than the full suite. If the same error occurs twice, stop retrying and report the root cause.
