---
name: deploy
description: Merge dev changes into main, deploy them to production (mystica.jp), and verify. Use only when the user explicitly asks, such as 「deployして」「デプロイして」「本番に反映して」. Never just because work is finished.
---

# Deploy

When asked, carry it through to the end without stopping for confirmation, except at steps that say to confirm.
If your personal memory has environment-specific notes, read them first.

1. **Check the target**
   - After `git fetch`, check `git status` and `git log origin/main..dev`.
   - If there are uncommitted changes, ask the user whether to include them.
   - From the changed locations, decide which target to update (`frontend` / `backend` / `all`).
2. **Check that it is safe to publish**
   - The repository is public. Check the diff of unpushed commits for secrets. If you find any, stop and report.
   - If there are entity changes, the DB structure changes at startup. Take a DB backup first. If that is not possible, ask the user.
3. **Merge into main**
   - Push `dev` and create a PR from `dev` to `main`.
   - When all CI checks pass, merge with `gh pr merge <number> --merge --match-head-commit <SHA>`. If it fails, stop and report.
4. **Wait for the image**
   - Wait for `build.yml` on `main` to succeed for the merge commit.
5. **Deploy**
   - `gh workflow run deploy.yml --ref main -f target=<target> -f tag=<full merge commit SHA> -f force=false`
   - A backend update is aborted while Minecraft is running. `force=true` disconnects players and stops Minecraft, so always confirm with the user first.
6. **Verify**
   - `https://mystica.jp` returns 200, and unauthenticated `/api/auth/me` returns 403.
   - If the backend was updated, confirm that startup completed and the logs show no errors. Do not post logs in a public place.
7. **Report**
   - Report what was deployed, the SHA, and the verification results. Also state anything that could not be verified.
   - If Minecraft is still stopped, tell the user it needs to be started.

## Revert

Run `deploy.yml` with the earlier commit SHA as `tag`. The DB structure does not revert. Minecraft also stops when the backend is reverted.
