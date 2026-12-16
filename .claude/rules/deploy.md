---
paths:
  - "deploy/**"
  - "nginx/**"
  - "docker-compose.yml"
  - ".github/workflows/**"
  - "**/Dockerfile"
  - "frontend/nginx.conf"
  - "backend/src/main/resources/application.properties"
---

# Production setup and deployment

Deploy steps are in the `deploy` skill. Run them only when requested.
`deploy/release.ps1` (IntelliJ run configuration in `.run/`) runs the same steps for the user. Keep both in sync. Never run it without `-CheckOnly` unless asked.

- A push to `main` makes `build.yml` build the image, tag it with the commit SHA, and store it in GHCR. To deploy to production, run `deploy.yml` manually.
- `npm run deploy` in `frontend/package.json` is for the old gh-pages setup. Do not use it.
- Updating the backend also stops Minecraft. It is not restarted automatically.
- `stop_grace_period` in `docker-compose.yml` makes the server wait until the world is saved. Do not shorten it.
- Production is ARM64. When changing images or dependencies, choose ones that run on `linux/arm64`.
- The upload limit (100MB) must match in `nginx/nginx.conf`, `frontend/nginx.conf`, and `application.properties`.
- When adding environment variables, update `application.properties`, `docker-compose.yml`, and the dummy values in `build.yml` together, and tell the user which key names the production `.env` needs.
- Because of `ddl-auto=update`, entity changes are applied to the DB at startup. Going back to a previous image does not revert the DB.
- Actions logs are public. Do not output `.env`, container logs, or tokens.
- Before passing workflow inputs to the server, validate their format (see the tag validation in `deploy.yml`).
- Keep shell scripts as LF (`.gitattributes`).
